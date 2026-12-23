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
 * member may read. Nothing here comes from what the browser says about itself.
 *
 * @param question the question as it will be sent, stripped
 * @param excerpts the authorized excerpts close enough to the question, nearest first; empty when
 *        none is close enough or the member may read no knowledge
 * @param retrieved how many excerpts the search returned, before dropping those too far from the
 *        question
 * @param retrievalLatency how long the search took, zero when none was made
 */
record AssistantContext(UUID organizationId, String role, Audience audience, String question,
		List<KnowledgeExcerpt> excerpts, int retrieved, Duration retrievalLatency) {

	AssistantContext {
		excerpts = List.copyOf(excerpts);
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
