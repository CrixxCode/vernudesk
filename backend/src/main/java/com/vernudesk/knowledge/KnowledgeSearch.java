package com.vernudesk.knowledge;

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
}
