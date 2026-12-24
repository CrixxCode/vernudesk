package com.vernudesk.assistant.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.assistant.internal.AssistantAnswers.Outcome;
import com.vernudesk.assistant.internal.AssistantAnswers.Source;
import com.vernudesk.assistant.internal.AssistantContext.Audience;
import com.vernudesk.assistant.internal.ConversationStore.Conversation;
import com.vernudesk.assistant.internal.ConversationStore.NewTurn;
import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSearch;
import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * The member's saved conversations with the assistant (VD-S5-13, ADR-0015, VD-052). The rules:
 * <ul>
 * <li>a conversation belongs to the membership that wrote it, and only that membership lists,
 * opens, continues or deletes it (2.A): anything else answers 404, like a conversation that does
 * not exist;</li>
 * <li>it keeps the audience it was created with, and a staff conversation is hidden from an author
 * who is a customer now (3.A);</li>
 * <li>its sources are references, resolved again when it is opened with the reader's current
 * permissions: a passage that changed or that the reader may not read now comes back as
 * unavailable, without its title or text (4.C);</li>
 * <li>at most {@value #MAX_CONVERSATIONS} conversations per membership, the oldest deleted to make
 * room, and {@value #MAX_TURNS} turns each; deleting is physical, and a conversation whose last
 * message is older than {@value #RETENTION_DAYS} days is never shown and is purged (5.A).</li>
 * </ul>
 * Every operation starts with {@link OrganizationAccess#require} for {@code assistant:use}, which
 * binds the organization for row-level security.
 *
 * <p><b>Purge (provisional).</b> ADR-0015 chose a daily job over every active organization (6.A),
 * but the backend cannot list them: the row-level security of {@code organizations.organizations}
 * only shows the organization bound or those the current account belongs to. Until the owner
 * decides how (a new database function or 6.B), the expired conversations of an organization are
 * purged when one of its members uses the history, at most once a day per organization and
 * application instance, under the organization the member was just authorized in. Reads skip
 * expired conversations in any case.
 */
@Service
class Conversations {

	/** The most conversations a membership keeps (ADR-0015 section 5). */
	static final int MAX_CONVERSATIONS = 50;

	/** The most turns of a conversation (ADR-0015 section 5); the database checks it too. */
	static final int MAX_TURNS = 100;

	/** Days since its last message after which a conversation expires (ADR-0015 section 5). */
	static final int RETENTION_DAYS = 30;

	/** The longest title, the first question cut, in characters. */
	static final int MAX_TITLE_LENGTH = 80;

	private static final Duration PURGE_INTERVAL = Duration.ofDays(1);

	private final OrganizationAccess access;
	private final KnowledgeSearch knowledge;
	private final ConversationStore store;
	private final TransactionTemplate readWrite;
	private final TransactionTemplate readOnly;
	private final Map<UUID, Instant> lastPurges = new ConcurrentHashMap<>();

	Conversations(OrganizationAccess access, KnowledgeSearch knowledge, ConversationStore store,
			PlatformTransactionManager transactions) {
		this.access = access;
		this.knowledge = knowledge;
		this.store = store;
		this.readWrite = new TransactionTemplate(transactions);
		this.readOnly = new TransactionTemplate(transactions);
		this.readOnly.setReadOnly(true);
	}

	/**
	 * The newest turns of the member's conversation, to send to the model with a follow-up, in the
	 * caller's transaction, where the member was just authorized.
	 *
	 * @throws ConversationNotFoundException if it is not visible to the member
	 * @throws ConversationFullException if it already has {@value #MAX_TURNS} turns
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public List<ConversationHistory.Turn> resume(OrganizationMember member, UUID conversationId) {
		var conversation = find(member, conversationId, false);
		if (conversation.turnCount() >= MAX_TURNS) {
			throw new ConversationFullException();
		}
		var turns = store.turns(member.organizationId(), conversationId, ConversationHistory.MAX_TURNS)
			.stream()
			.map(turn -> new ConversationHistory.Turn(turn.question(), turn.answer(),
					turn.outcome() == Outcome.CONVERSATION))
			.toList();
		return ConversationHistory.of(turns);
	}

	/**
	 * Keeps a finished turn, in a new conversation without an id, and returns the conversation's
	 * id. The member is checked again: they may have lost access while the model answered.
	 *
	 * @throws ConversationNotFoundException if the conversation is no longer visible to the member
	 * @throws ConversationFullException if it already has {@value #MAX_TURNS} turns
	 */
	UUID record(UUID organizationId, UUID conversationId, NewTurn turn) {
		return readWrite.execute(status -> {
			var member = access.require(organizationId, OrganizationPermission.ASSISTANT_USE);
			purgeIfDue(organizationId);
			if (conversationId == null) {
				store.keepLatest(organizationId, member.membershipId(), MAX_CONVERSATIONS - 1);
				var id = store.create(organizationId, member.membershipId(), Audience.of(member),
						titleOf(turn.question()));
				store.append(organizationId, id, 1, turn);
				return id;
			}
			var conversation = find(member, conversationId, true);
			if (conversation.turnCount() >= MAX_TURNS) {
				throw new ConversationFullException();
			}
			store.append(organizationId, conversationId, conversation.turnCount() + 1, turn);
			return conversationId;
		});
	}

	/** The member's conversations, the latest message first, at most {@value #MAX_CONVERSATIONS}. */
	List<Summary> list(UUID organizationId) {
		return readWrite.execute(status -> {
			var member = access.require(organizationId, OrganizationPermission.ASSISTANT_USE);
			purgeIfDue(organizationId);
			return store.list(organizationId, member.membershipId(), isStaff(member), MAX_CONVERSATIONS)
				.stream()
				.map(Summary::of)
				.toList();
		});
	}

	/**
	 * The member's conversation with its turns, oldest first, and their sources as the member may
	 * read them now.
	 *
	 * @throws ConversationNotFoundException if it is not visible to the member
	 */
	Detail open(UUID organizationId, UUID conversationId) {
		return readOnly.execute(status -> {
			var member = access.require(organizationId, OrganizationPermission.ASSISTANT_USE);
			var conversation = find(member, conversationId, false);
			var turns = store.turns(organizationId, conversationId, null);
			var chunkIds = turns.stream().flatMap(turn -> turn.sources().stream()).map(source -> source.chunkId())
				.distinct()
				.toList();
			Map<UUID, KnowledgeExcerpt> passages = chunkIds.isEmpty() || !readsKnowledge(member) ? Map.of()
					: knowledge.passages(organizationId, chunkIds)
						.stream()
						.collect(Collectors.toMap(KnowledgeExcerpt::chunkId, Function.identity()));
			var views = turns.stream()
				.map(turn -> new TurnView(turn.position(), turn.question(), turn.outcome(), turn.answer(),
						turn.createdAt(), turn.sources().stream().map(source -> {
							var passage = passages.get(source.chunkId());
							// The document must still be the one cited; a chunk never moves, but check anyway.
							return passage != null && passage.documentId().equals(source.documentId())
									? Source.of(source.number(), passage) : Source.unavailable(source.number());
						}).toList()))
				.toList();
			return new Detail(conversation.id(), conversation.title(), conversation.createdAt(),
					conversation.lastMessageAt(), views);
		});
	}

	/**
	 * Deletes the member's conversation.
	 *
	 * @throws ConversationNotFoundException if it is not visible to the member
	 */
	void delete(UUID organizationId, UUID conversationId) {
		readWrite.executeWithoutResult(status -> {
			var member = access.require(organizationId, OrganizationPermission.ASSISTANT_USE);
			if (!store.delete(organizationId, member.membershipId(), conversationId, isStaff(member))) {
				throw new ConversationNotFoundException();
			}
		});
	}

	/** Deletes all the member's conversations in the organization, also those hidden from them. */
	void deleteAll(UUID organizationId) {
		readWrite.executeWithoutResult(status -> {
			var member = access.require(organizationId, OrganizationPermission.ASSISTANT_USE);
			store.deleteAll(organizationId, member.membershipId());
		});
	}

	/**
	 * The first question as a title: on one line, cut to {@value #MAX_TITLE_LENGTH} characters
	 * with an ellipsis. The model is not asked, so that no quota is spent.
	 */
	static String titleOf(String question) {
		var title = question.strip().replaceAll("\\s+", " ");
		if (title.codePointCount(0, title.length()) > MAX_TITLE_LENGTH) {
			title = title.substring(0, title.offsetByCodePoints(0, MAX_TITLE_LENGTH - 1)).stripTrailing() + "…";
		}
		return title;
	}

	private Conversation find(OrganizationMember member, UUID conversationId, boolean lock) {
		return store.find(member.organizationId(), member.membershipId(), conversationId, isStaff(member), lock)
			.orElseThrow(ConversationNotFoundException::new);
	}

	/** In a read-write transaction where the organization was just authorized. */
	private void purgeIfDue(UUID organizationId) {
		var now = Instant.now();
		var last = lastPurges.get(organizationId);
		if (last != null && last.plus(PURGE_INTERVAL).isAfter(now)) {
			return;
		}
		store.purge(organizationId);
		lastPurges.put(organizationId, now);
	}

	/** For the tests: the next use of the organization purges it. */
	void forgetPurges() {
		lastPurges.clear();
	}

	private static boolean isStaff(OrganizationMember member) {
		return Audience.of(member) == Audience.STAFF;
	}

	private static boolean readsKnowledge(OrganizationMember member) {
		return member.has(OrganizationPermission.KNOWLEDGE_MANAGE)
				|| member.has(OrganizationPermission.KNOWLEDGE_READ_INTERNAL)
				|| member.has(OrganizationPermission.KNOWLEDGE_READ_SHARED);
	}

	/** A conversation in the list. {@code turnCount} is how many questions it has. */
	record Summary(UUID id, String title, int turnCount, Instant createdAt, Instant lastMessageAt) {

		static Summary of(Conversation conversation) {
			return new Summary(conversation.id(), conversation.title(), conversation.turnCount(),
					conversation.createdAt(), conversation.lastMessageAt());
		}
	}

	/** A conversation opened, with its turns, oldest first. */
	record Detail(UUID id, String title, Instant createdAt, Instant lastMessageAt, List<TurnView> turns) {
	}

	/**
	 * A saved turn as the member may read it now.
	 *
	 * @param answer the text shown then, with its citations; {@code null} without evidence
	 * @param sources the cited excerpts, by number; an unavailable one has only its number
	 */
	record TurnView(int position, String question, Outcome outcome, String answer, Instant createdAt,
			List<Source> sources) {
	}
}
