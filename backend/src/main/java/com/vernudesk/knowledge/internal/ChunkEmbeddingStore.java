package com.vernudesk.knowledge.internal;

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
