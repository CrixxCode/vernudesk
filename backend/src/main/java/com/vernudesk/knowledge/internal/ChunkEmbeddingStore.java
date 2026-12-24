package com.vernudesk.knowledge.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The vectors of the chunks, {@code knowledge.knowledge_chunk_embeddings} (ADR-0011, VD-047).
 * Plain SQL, without a JPA entity: the {@code vector} type travels as its text form
 * ({@code [0.1,0.2,…]}) and PostgreSQL casts it. The table has row-level security, so every
 * statement runs in the caller's transaction, with the organization already bound. Vectors are
 * never returned by the API.
 */
@Component
class ChunkEmbeddingStore {

	private final JdbcTemplate jdbcTemplate;

	ChunkEmbeddingStore(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/** Stores the vector of each chunk; the chunks must already be written in this transaction. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void insert(UUID organizationId, String model, List<ChunkVector> vectors) {
		if (vectors.isEmpty()) {
			return;
		}
		jdbcTemplate.batchUpdate("""
				INSERT INTO knowledge.knowledge_chunk_embeddings (chunk_id, organization_id, model, embedding)
				VALUES (?, ?, ?, ?::vector)""",
				vectors.stream()
					.map(vector -> new Object[] { vector.chunkId(), organizationId, model, toText(vector.values()) })
					.toList());
	}

	/**
	 * The chunks of published documents closest to the query by cosine distance, nearest first
	 * (ADR-0011). Without {@code includeInternal}, only documents shared with customers. The HNSW
	 * index keeps scanning until it finds {@code limit} rows that pass the filters, in exact order
	 * (pgvector 0.8 iterative scans); otherwise a filtered query could return fewer rows than exist.
	 */
	@Transactional(propagation = Propagation.MANDATORY, readOnly = true)
	public List<ChunkSearch.ChunkMatch> nearest(UUID organizationId, String model, float[] query,
			boolean includeInternal, int limit) {
		jdbcTemplate.queryForObject("SELECT set_config('hnsw.iterative_scan', 'strict_order', true)", String.class);
		var vector = toText(query);
		return jdbcTemplate.query("""
				SELECT d.id AS document_id, d.title, d.document_type, c.id AS chunk_id, c.chunk_index, c.page_number,
				       c.content, e.embedding <=> ?::vector AS distance
				FROM knowledge.knowledge_chunk_embeddings e
				JOIN knowledge.knowledge_chunks c ON c.organization_id = e.organization_id AND c.id = e.chunk_id
				JOIN knowledge.knowledge_documents d ON d.organization_id = c.organization_id AND d.id = c.document_id
				WHERE e.organization_id = ?
				  AND e.model = ?
				  AND d.publication_status = 'PUBLISHED'
				  AND (? OR d.visibility = 'SHARED_WITH_CUSTOMERS')
				ORDER BY e.embedding <=> ?::vector
				LIMIT ?""",
				(row, number) -> new ChunkSearch.ChunkMatch(row.getObject("document_id", UUID.class),
						row.getString("title"), DocumentType.valueOf(row.getString("document_type")),
						row.getObject("chunk_id", UUID.class), row.getInt("chunk_index"),
						row.getObject("page_number", Integer.class), row.getString("content"),
						row.getDouble("distance")),
				vector, organizationId, model, includeInternal, vector, limit);
	}

	/**
	 * The chunks with these ids of published documents, only shared ones without
	 * {@code includeInternal}. Their vectors are not needed, so a chunk is returned whatever the
	 * model it was embedded with; it lives here because this is the store of {@link ChunkSearch}.
	 */
	@Transactional(propagation = Propagation.MANDATORY, readOnly = true)
	public List<ChunkSearch.ChunkMatch> passages(UUID organizationId, Collection<UUID> chunkIds,
			boolean includeInternal) {
		return jdbcTemplate.query("""
				SELECT d.id AS document_id, d.title, d.document_type, c.id AS chunk_id, c.chunk_index, c.page_number,
				       c.content
				FROM knowledge.knowledge_chunks c
				JOIN knowledge.knowledge_documents d ON d.organization_id = c.organization_id AND d.id = c.document_id
				WHERE c.organization_id = ?
				  AND c.id = ANY (?)
				  AND d.publication_status = 'PUBLISHED'
				  AND (? OR d.visibility = 'SHARED_WITH_CUSTOMERS')""",
				(row, number) -> new ChunkSearch.ChunkMatch(row.getObject("document_id", UUID.class),
						row.getString("title"), DocumentType.valueOf(row.getString("document_type")),
						row.getObject("chunk_id", UUID.class), row.getInt("chunk_index"),
						row.getObject("page_number", Integer.class), row.getString("content"), 0),
				organizationId, chunkIds.toArray(UUID[]::new), includeInternal);
	}

	/** The text form of a vector, as pgvector reads it. */
	static String toText(float[] values) {
		var text = new StringBuilder(values.length * 12).append('[');
		for (int i = 0; i < values.length; i++) {
			if (i > 0) {
				text.append(',');
			}
			text.append(values[i]);
		}
		return text.append(']').toString();
	}

	record ChunkVector(UUID chunkId, float[] values) {
	}
}
