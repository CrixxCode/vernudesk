package com.vernudesk.assistant.internal;

import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSearch;
import com.vernudesk.knowledge.KnowledgeSearchUnavailableException;
import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * Resolves the context of a question in the backend before anything is retrieved (VD-S4-03,
 * AGENTS.md section 8). Only the organization id comes from the request, and only as the
 * organization to check; the account comes from the session, and the role and permissions from
 * its membership in that organization. The steps go in this order, so that each one spends
 * nothing when an earlier one fails:
 * <ol>
 * <li>the question has between 1 and {@value #MAX_QUESTION_LENGTH} characters;</li>
 * <li>the member holds {@code assistant:use} in that organization ({@link OrganizationAccess},
 * in a short transaction): 404 for a non-member, 403 without the permission;</li>
 * <li>in the same transaction, the conversation to continue, if any, is the member's and is not
 * full, and its newest turns are read from the database ({@link Conversations}, VD-S5-13): 404
 * and 409 otherwise, before any quota is spent;</li>
 * <li>a chat model and an embedding model are configured;</li>
 * <li>the question fits the assistant's limits ({@link AssistantLimits}), and is counted;</li>
 * <li>{@link KnowledgeSearch} returns at most {@value #MAX_EXCERPTS} excerpts the member may
 * read, filtered in the database by organization, publication and visibility; those farther from
 * the question than the maximum distance are dropped (VD-S4-06), so that the model never gets
 * passages unrelated to it.</li>
 * </ol>
 * With earlier turns (VD-S5-12, ADR-0014 section 2) there are two searches: the question alone, which
 * finds a new topic, and the question after the previous one, which finds what a follow-up such as
 * "and how long does it take?" refers to. The previous question is the newest one the model did not
 * take as conversation, so that a "thanks!" in between does not hide the topic; with none, there is
 * only the first search (VD-053). Each excerpt keeps its nearer distance, and the nearest
 * {@value #MAX_EXCERPTS} go on. Both searches go through {@link KnowledgeSearch}, so the history
 * changes the words searched, never which documents may be found.
 * No transaction stays open while the embedding provider answers. Once the member is authorized,
 * a question refused by the limits or by an unavailable model or search is recorded in
 * {@link AssistantUsage}, without its content; earlier refusals are not, since the organization and
 * the role are not known to be the member's.
 */
@Service
class AssistantContexts {

	/** The longest question, in characters (ADR-0013 section 3). */
	static final int MAX_QUESTION_LENGTH = 1000;

	/** The most excerpts sent to the model with a question (ADR-0013 section 3). */
	static final int MAX_EXCERPTS = 5;

	private final OrganizationAccess access;
	private final AssistantModel model;
	private final KnowledgeSearch knowledge;
	private final AssistantLimits limits;
	private final AssistantUsage usage;
	private final Conversations conversations;
	private final double maxDistance;
	private final TransactionTemplate readOnly;

	/**
	 * @param maxDistance the largest cosine distance between the question and an excerpt sent to the
	 *        model, above 0 and at most 2 (VD-S4-06)
	 */
	AssistantContexts(OrganizationAccess access, AssistantModel model, KnowledgeSearch knowledge,
			AssistantLimits limits, AssistantUsage usage, Conversations conversations,
			@Value("${vernudesk.assistant.retrieval.max-distance}") double maxDistance,
			PlatformTransactionManager transactions) {
		if (!(maxDistance > 0 && maxDistance <= 2)) {
			throw new IllegalArgumentException("The assistant's maximum distance must be above 0 and at most 2");
		}
		this.maxDistance = maxDistance;
		this.access = access;
		this.model = model;
		this.knowledge = knowledge;
		this.limits = limits;
		this.usage = usage;
		this.conversations = conversations;
		this.readOnly = new TransactionTemplate(transactions);
		this.readOnly.setReadOnly(true);
	}

	/**
	 * @throws InvalidQuestionException if the question is blank or too long
	 * @throws com.vernudesk.organizations.OrganizationNotFoundException if the account is not an
	 *         active member of an active organization with that id
	 * @throws com.vernudesk.organizations.OrganizationAccessDeniedException without
	 *         {@code assistant:use}
	 * @throws AssistantUnavailableException without a model, or if the embedding provider fails
	 * @throws AssistantLimitExceededException over one of the limits
	 */
	AssistantContext resolve(UUID organizationId, String question) {
		return resolve(organizationId, question, null);
	}

	/**
	 * @param conversationId the member's conversation to continue, or {@code null} for a new one
	 * @throws ConversationNotFoundException if that conversation is not visible to the member
	 * @throws ConversationFullException if it already has {@value Conversations#MAX_TURNS} turns
	 * @see #resolve(UUID, String)
	 */
	AssistantContext resolve(UUID organizationId, String question, UUID conversationId) {
		var text = validated(question);
		var started = readOnly.execute(status -> {
			var authorized = access.require(organizationId, OrganizationPermission.ASSISTANT_USE);
			return new Started(authorized,
					conversationId == null ? List.of() : conversations.resume(authorized, conversationId));
		});
		var member = started.member();
		var turns = started.turns();
		if (!model.isAvailable() || !knowledge.isAvailable()) {
			usage.notConfigured(organizationId, member.role(), turns.size());
			throw new AssistantUnavailableException("The assistant has no chat or embedding model configured");
		}
		try {
			limits.acquire(organizationId, member.userId());
		}
		catch (AssistantLimitExceededException ex) {
			usage.limited(organizationId, member.role(), turns.size(), ex.limit());
			throw ex;
		}
		// A member who may read no knowledge gets no excerpts, and no search is made for them.
		var readsKnowledge = member.has(OrganizationPermission.KNOWLEDGE_MANAGE)
				|| member.has(OrganizationPermission.KNOWLEDGE_READ_INTERNAL)
				|| member.has(OrganizationPermission.KNOWLEDGE_READ_SHARED);
		if (!readsKnowledge) {
			return new AssistantContext(organizationId, member.role(), AssistantContext.Audience.of(member), text,
					turns, List.of(), List.of(), Duration.ZERO);
		}
		long start = System.nanoTime();
		List<KnowledgeExcerpt> excerpts;
		try {
			excerpts = knowledge.search(organizationId, text, MAX_EXCERPTS);
			var topic = ConversationHistory.topicQuestion(turns);
			if (topic.isPresent()) {
				var followUp = topic.get() + "\n" + text;
				excerpts = nearest(excerpts, knowledge.search(organizationId, followUp, MAX_EXCERPTS));
			}
		}
		catch (KnowledgeSearchUnavailableException ex) {
			var unavailable = new AssistantUnavailableException("The knowledge search is not available", ex);
			usage.unavailable(organizationId, member.role(), turns.size(), Duration.ofNanos(System.nanoTime() - start),
					unavailable);
			throw unavailable;
		}
		var latency = Duration.ofNanos(System.nanoTime() - start);
		var close = excerpts.stream().filter(excerpt -> excerpt.distance() <= maxDistance).toList();
		var distances = excerpts.stream().map(KnowledgeExcerpt::distance).toList();
		return new AssistantContext(organizationId, member.role(), AssistantContext.Audience.of(member), text, turns,
				close, distances, latency);
	}

	/**
	 * The excerpts of both searches, each once with its nearer distance, nearest first, at most
	 * {@value #MAX_EXCERPTS}.
	 */
	static List<KnowledgeExcerpt> nearest(List<KnowledgeExcerpt> alone, List<KnowledgeExcerpt> followUp) {
		var byChunk = new LinkedHashMap<UUID, KnowledgeExcerpt>();
		for (var excerpt : alone) {
			byChunk.merge(excerpt.chunkId(), excerpt, AssistantContexts::nearer);
		}
		for (var excerpt : followUp) {
			byChunk.merge(excerpt.chunkId(), excerpt, AssistantContexts::nearer);
		}
		return byChunk.values()
			.stream()
			.sorted(Comparator.comparingDouble(KnowledgeExcerpt::distance))
			.limit(MAX_EXCERPTS)
			.toList();
	}

	private static KnowledgeExcerpt nearer(KnowledgeExcerpt one, KnowledgeExcerpt other) {
		return other.distance() < one.distance() ? other : one;
	}

	/** The member and the newest turns of their conversation, read in one transaction. */
	private record Started(OrganizationMember member, List<ConversationHistory.Turn> turns) {
	}

	private static String validated(String question) {
		var text = question == null ? "" : question.strip();
		if (text.isEmpty() || text.codePointCount(0, text.length()) > MAX_QUESTION_LENGTH) {
			throw new InvalidQuestionException(
					"The question must have between 1 and %d characters".formatted(MAX_QUESTION_LENGTH));
		}
		return text;
	}
}
