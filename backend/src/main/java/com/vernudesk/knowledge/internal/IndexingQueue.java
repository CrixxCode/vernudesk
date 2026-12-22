package com.vernudesk.knowledge.internal;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The indexing queue, {@code knowledge.indexing_jobs} (ADR-0010, VD-046). The table has no
 * row-level security and holds identifiers only, so these statements need no organization
 * context; whatever the indexer then reads about a document runs under its organization's
 * context. Plain SQL keeps the locking explicit ({@code FOR UPDATE SKIP LOCKED}).
 */
@Component
class IndexingQueue {

	/** How long a claimed job stays reserved; after that, another run may claim it again. */
	static final Duration LEASE = Duration.ofMinutes(10);

	private final JdbcTemplate jdbcTemplate;

	IndexingQueue(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * Queues the document's current generation, in the caller's transaction (transactional
	 * outbox): if it rolls back, nothing is queued. A job already queued for the document is reset.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void schedule(UUID organizationId, UUID documentId, long generation) {
		jdbcTemplate.update("""
				INSERT INTO knowledge.indexing_jobs (organization_id, document_id, generation)
				VALUES (?, ?, ?)
				ON CONFLICT (document_id) DO UPDATE
				SET generation = EXCLUDED.generation, attempts = 0, available_at = now(), locked_until = NULL,
				    updated_at = now()""", organizationId, documentId, generation);
	}

	/**
	 * Reserves up to {@code limit} jobs that are due and not reserved, oldest first, and counts an
	 * attempt for each. Concurrent runs skip the rows another one is claiming.
	 */
	@Transactional
	public List<ClaimedJob> claim(int limit) {
		return jdbcTemplate.query("""
				UPDATE knowledge.indexing_jobs
				SET locked_until = now() + make_interval(secs => ?), attempts = attempts + 1, updated_at = now()
				WHERE id IN (
				    SELECT id FROM knowledge.indexing_jobs
				    WHERE available_at <= now() AND (locked_until IS NULL OR locked_until < now())
				    ORDER BY available_at
				    LIMIT ?
				    FOR UPDATE SKIP LOCKED)
				RETURNING id, organization_id, document_id, generation, attempts""",
				(row, number) -> new ClaimedJob(row.getObject("id", UUID.class),
						row.getObject("organization_id", UUID.class), row.getObject("document_id", UUID.class),
						row.getLong("generation"), row.getInt("attempts")),
				LEASE.toSeconds(), limit);
	}

	/** Releases the job until {@code delay} from now, unless it was queued again meanwhile. */
	@Transactional
	public void retryLater(ClaimedJob job, Duration delay) {
		jdbcTemplate.update("""
				UPDATE knowledge.indexing_jobs
				SET available_at = now() + make_interval(secs => ?), locked_until = NULL, updated_at = now()
				WHERE id = ? AND generation = ?""", delay.toSeconds(), job.id(), job.generation());
	}

	/** Removes the job once its generation is done with, unless it was queued again meanwhile. */
	@Transactional
	public void complete(ClaimedJob job) {
		jdbcTemplate.update("DELETE FROM knowledge.indexing_jobs WHERE id = ? AND generation = ?", job.id(),
				job.generation());
	}

	/** A reserved job; {@code attempts} includes the current one. */
	record ClaimedJob(UUID id, UUID organizationId, UUID documentId, long generation, int attempts) {
	}
}
