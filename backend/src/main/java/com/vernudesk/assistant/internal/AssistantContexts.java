package com.vernudesk.assistant.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSearch;
import com.vernudesk.knowledge.KnowledgeSearchUnavailableException;
import com.vernudesk.organizations.OrganizationAccess;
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
 * <li>a chat model and an embedding model are configured;</li>
 * <li>the question fits the assistant's limits ({@link AssistantLimits}), and is counted;</li>
 * <li>{@link KnowledgeSearch} returns at most {@value #MAX_EXCERPTS} excerpts the member may
 * read, filtered in the database by organization, publication and visibility.</li>
 * </ol>
 * No transaction stays open while the embedding provider answers.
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
	private final TransactionTemplate readOnly;

	AssistantContexts(OrganizationAccess access, AssistantModel model, KnowledgeSearch knowledge,
			AssistantLimits limits, PlatformTransactionManager transactions) {
		this.access = access;
		this.model = model;
		this.knowledge = knowledge;
		this.limits = limits;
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
		var text = validated(question);
		var member = readOnly.execute(status -> access.require(organizationId, OrganizationPermission.ASSISTANT_USE));
		if (!model.isAvailable() || !knowledge.isAvailable()) {
			throw new AssistantUnavailableException("The assistant has no chat or embedding model configured");
		}
		limits.acquire(organizationId, member.userId());
		// A member who may read no knowledge gets no excerpts, and no search is made for them.
		var readsKnowledge = member.has(OrganizationPermission.KNOWLEDGE_MANAGE)
				|| member.has(OrganizationPermission.KNOWLEDGE_READ_INTERNAL)
				|| member.has(OrganizationPermission.KNOWLEDGE_READ_SHARED);
		var excerpts = readsKnowledge ? search(organizationId, text) : List.<KnowledgeExcerpt>of();
		return new AssistantContext(organizationId, member.role(), AssistantContext.Audience.of(member), text,
				excerpts);
	}

	private List<KnowledgeExcerpt> search(UUID organizationId, String question) {
		try {
			return knowledge.search(organizationId, question, MAX_EXCERPTS);
		}
		catch (KnowledgeSearchUnavailableException ex) {
			throw new AssistantUnavailableException("The knowledge search is not available", ex);
		}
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
