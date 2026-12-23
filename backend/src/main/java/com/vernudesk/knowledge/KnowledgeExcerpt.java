package com.vernudesk.knowledge;

import java.util.UUID;

/**
 * A passage found by {@link KnowledgeSearch}, with what is needed to cite it: the document, its
 * type and, for a PDF, the page. Never its vector.
 *
 * @param pageNumber the page of a PDF where the passage starts, or {@code null} for an article
 * @param distance the cosine distance to the question: 0 is identical, larger is less related
 */
public record KnowledgeExcerpt(UUID documentId, String documentTitle, KnowledgeSourceType sourceType, UUID chunkId,
		int chunkIndex, Integer pageNumber, String content, double distance) {
}
