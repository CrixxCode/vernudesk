package com.vernudesk.knowledge;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Finds the passages of the knowledge base that answer a question, among those the current member
 * may consult (VD-048): the assistant's only way into the library (VD-S4-02, ADR-0013).
 *
 * <p>Before the question leaves the backend to be turned into a vector, the membership is checked
 * with {@code OrganizationAccess}, which answers 404 for an organization the account is not an
 * active member of. The passages then come from the database already filtered by organization,
 * publication and visibility; nothing else is ever returned.
 */
public interface KnowledgeSearch {

	/** The most passages one search returns. */
	int MAX_EXCERPTS = 20;

	/** Whether an embedding model is configured; without one, no question can be searched. */
	boolean isAvailable();

	/**
	 * The passages closest to the question, nearest first, at most {@code limit} of them.
	 *
	 * @throws IllegalArgumentException if the question is blank or the limit is not between 1 and
	 * {@link #MAX_EXCERPTS}
	 * @throws KnowledgeSearchUnavailableException if there is no embedding model or the provider
	 * failed to turn the question into a vector
	 */
	List<KnowledgeExcerpt> search(UUID organizationId, String question, int limit);

	/** The most passages {@link #passages} looks up at once: 100 turns of 5 sources. */
	int MAX_PASSAGES = 500;

	/**
	 * The current passages with these ids that the member may consult now, in no particular order:
	 * those of published documents of the organization, and only shared ones unless the member
	 * reads internal documents (VD-S5-13, ADR-0015 section 4). An id that is not returned names a
	 * passage that no longer exists (its document changed, VD-048) or that the member may not read
	 * now. No embedding model is needed, and the distance of each passage is 0.
	 *
	 * @throws IllegalArgumentException with more than {@link #MAX_PASSAGES} ids
	 * @throws com.vernudesk.organizations.OrganizationNotFoundException if the account is not an
	 * active member of an active organization with that id
	 * @throws com.vernudesk.organizations.OrganizationAccessDeniedException if the member may read
	 * no knowledge
	 */
	List<KnowledgeExcerpt> passages(UUID organizationId, Collection<UUID> chunkIds);
}
