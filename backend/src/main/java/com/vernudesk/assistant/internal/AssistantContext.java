package com.vernudesk.assistant.internal;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * Everything the assistant knows about one question, resolved in the backend (VD-S4-03): the
 * organization of the request path, the role of the signed-in member in it, and the excerpts that
 * member may read. Nothing here comes from what the browser says about itself; the history is read
 * from the member's saved conversation (VD-S5-13), trimmed, and only helps the model understand the
 * question.
 *
 * @param question the question as it will be sent, stripped
 * @param history the earlier turns sent with it, oldest first, already trimmed
 *        ({@link ConversationHistory}); empty for a first question
 * @param excerpts the authorized excerpts close enough to the question, nearest first; empty when
 *        none is close enough or the member may read no knowledge
 * @param distances the cosine distance to the question of each excerpt the search returned, nearest
 *        first, before dropping those too far from it: what the logs keep to calibrate the
 *        threshold, without any content
 * @param retrievalLatency how long the search took, zero when none was made
 */
record AssistantContext(UUID organizationId, String role, Audience audience, String question,
		List<ConversationHistory.Turn> history, List<KnowledgeExcerpt> excerpts, List<Double> distances,
		Duration retrievalLatency) {

	AssistantContext {
		history = List.copyOf(history);
		excerpts = List.copyOf(excerpts);
		distances = List.copyOf(distances);
	}

	/** How many excerpts the search returned, before dropping those too far from the question. */
	int retrieved() {
		return distances.size();
	}

	/**
	 * Whom the answer is for, from the member's permissions in this organization: the staff also
	 * read internal documents, customers only those shared with them (ADR-0006, VD-045).
	 */
	enum Audience {
		STAFF, CUSTOMER;

		static Audience of(OrganizationMember member) {
			return member.has(OrganizationPermission.KNOWLEDGE_MANAGE)
					|| member.has(OrganizationPermission.KNOWLEDGE_READ_INTERNAL) ? STAFF : CUSTOMER;
		}
	}
}
