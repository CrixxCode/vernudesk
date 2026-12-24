package com.vernudesk.knowledge.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSearch;
import com.vernudesk.knowledge.KnowledgeSearchUnavailableException;
import com.vernudesk.knowledge.KnowledgeSourceType;
import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * {@link KnowledgeSearch} in three steps, so that no transaction stays open while the embedding
 * provider answers:
 * <ol>
 * <li>a short transaction checks the membership, before the question leaves the backend;</li>
 * <li>the question becomes a vector, outside any transaction;</li>
 * <li>{@link ChunkSearch} checks the membership again and searches with every filter in the
 * database (VD-048).</li>
 * </ol>
 */
@Service
class KnowledgeSearchService implements KnowledgeSearch {

	private final OrganizationAccess access;
	private final ChunkEmbedder embedder;
	private final ChunkSearch chunks;
	private final TransactionTemplate readOnly;

	KnowledgeSearchService(OrganizationAccess access, ChunkEmbedder embedder, ChunkSearch chunks,
			PlatformTransactionManager transactions) {
		this.access = access;
		this.embedder = embedder;
		this.chunks = chunks;
		this.readOnly = new TransactionTemplate(transactions);
		this.readOnly.setReadOnly(true);
	}

	@Override
	public boolean isAvailable() {
		return embedder.isAvailable();
	}

	@Override
	public List<KnowledgeExcerpt> search(UUID organizationId, String question, int limit) {
		if (question == null || question.isBlank()) {
			throw new IllegalArgumentException("The question must not be blank");
		}
		if (limit < 1 || limit > MAX_EXCERPTS) {
			throw new IllegalArgumentException("The limit must be between 1 and %d".formatted(MAX_EXCERPTS));
		}
		readOnly.executeWithoutResult(status -> access.requireAny(organizationId,
				OrganizationPermission.KNOWLEDGE_MANAGE, OrganizationPermission.KNOWLEDGE_READ_INTERNAL,
				OrganizationPermission.KNOWLEDGE_READ_SHARED));
		if (!embedder.isAvailable()) {
			throw new KnowledgeSearchUnavailableException("No embedding model is configured");
		}
		float[] vector;
		try {
			vector = embedder.embedQuery(question.strip());
		}
		catch (RuntimeException ex) {
			// Never the question in the message: it could end up in a log.
			throw new KnowledgeSearchUnavailableException("The embedding provider did not answer", ex);
		}
		return chunks.search(organizationId, vector, limit).stream().map(KnowledgeSearchService::toExcerpt).toList();
	}

	@Override
	public List<KnowledgeExcerpt> passages(UUID organizationId, Collection<UUID> chunkIds) {
		if (chunkIds.size() > MAX_PASSAGES) {
			throw new IllegalArgumentException("At most %d passages can be looked up".formatted(MAX_PASSAGES));
		}
		return chunks.passages(organizationId, chunkIds).stream().map(KnowledgeSearchService::toExcerpt).toList();
	}

	private static KnowledgeExcerpt toExcerpt(ChunkSearch.ChunkMatch match) {
		var type = match.documentType() == DocumentType.PDF ? KnowledgeSourceType.PDF : KnowledgeSourceType.ARTICLE;
		return new KnowledgeExcerpt(match.documentId(), match.documentTitle(), type, match.chunkId(),
				match.chunkIndex(), match.pageNumber(), match.content(), match.distance());
	}
}
