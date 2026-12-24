package com.vernudesk.knowledge.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * Finds the chunks closest to a query vector among those a member may consult (VD-S3-06, VD-048).
 * It is the only way to query the vectors; the assistant reaches it through the public
 * {@link com.vernudesk.knowledge.KnowledgeSearch} (VD-S4-02), and no controller may use it
 * ({@code ApplicationModulesTests}).
 *
 * <p>The filters are applied in the database, before anything is returned or handed to a model:
 * <ul>
 * <li>only the member's organization, checked with {@link OrganizationAccess} first;</li>
 * <li>only published documents: a draft keeps its chunks, so that publishing it again costs no
 * indexing, but none of them is ever found while it is a draft;</li>
 * <li>only documents shared with customers, unless the member reads internal documents;</li>
 * <li>only vectors of the current embedding model, the only ones comparable with the query.</li>
 * </ul>
 *
 * <p>The indexing status is not a filter: a change of title, text or file deletes the document's
 * chunks in the same transaction ({@link KnowledgeDocuments}), so the chunks that exist always
 * come from the current content, even while the document is reindexed or after a failure.
 */
@Service
class ChunkSearch {

	static final int MAX_RESULTS = 20;

	private final OrganizationAccess access;
	private final ChunkEmbeddingStore embeddings;
	private final ChunkEmbedder embedder;

	ChunkSearch(OrganizationAccess access, ChunkEmbeddingStore embeddings, ChunkEmbedder embedder) {
		this.access = access;
		this.embeddings = embeddings;
		this.embedder = embedder;
	}

	/**
	 * The chunks closest to the query, nearest first, at most {@code limit} of them.
	 *
	 * @throws IllegalArgumentException if the vector does not have the model's dimensions or the
	 * limit is not between 1 and {@link #MAX_RESULTS}
	 */
	@Transactional(readOnly = true)
	public List<ChunkMatch> search(UUID organizationId, float[] query, int limit) {
		if (query == null || query.length != ChunkEmbedder.DIMENSIONS) {
			throw new IllegalArgumentException("The query must have %d dimensions".formatted(ChunkEmbedder.DIMENSIONS));
		}
		if (limit < 1 || limit > MAX_RESULTS) {
			throw new IllegalArgumentException("The limit must be between 1 and %d".formatted(MAX_RESULTS));
		}
		var member = access.requireAny(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE,
				OrganizationPermission.KNOWLEDGE_READ_INTERNAL, OrganizationPermission.KNOWLEDGE_READ_SHARED);
		return embeddings.nearest(organizationId, embedder.modelName(), query, readsInternal(member), limit);
	}

	/**
	 * The chunks with these ids that the member may consult, with the same filters as
	 * {@link #search} except the model: only the organization, published documents and, unless the
	 * member reads internal documents, only those shared with customers. Their distance is 0.
	 */
	@Transactional(readOnly = true)
	public List<ChunkMatch> passages(UUID organizationId, Collection<UUID> chunkIds) {
		var member = access.requireAny(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE,
				OrganizationPermission.KNOWLEDGE_READ_INTERNAL, OrganizationPermission.KNOWLEDGE_READ_SHARED);
		if (chunkIds.isEmpty()) {
			return List.of();
		}
		return embeddings.passages(organizationId, chunkIds, readsInternal(member));
	}

	/** The library's managers consult what the staff consult: every published document. */
	private static boolean readsInternal(OrganizationMember member) {
		return member.has(OrganizationPermission.KNOWLEDGE_READ_INTERNAL)
				|| member.has(OrganizationPermission.KNOWLEDGE_MANAGE);
	}

	/** A chunk found, with what is needed to cite its source; never its vector. */
	record ChunkMatch(UUID documentId, String documentTitle, DocumentType documentType, UUID chunkId,
			int chunkIndex, Integer pageNumber, String content, double distance) {
	}
}
