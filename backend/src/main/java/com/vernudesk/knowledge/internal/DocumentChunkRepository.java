package com.vernudesk.knowledge.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Subject to row-level security, like {@link KnowledgeDocumentRepository}. */
interface DocumentChunkRepository extends JpaRepository<DocumentChunk, UUID> {

	List<DocumentChunk> findByOrganizationIdAndDocumentIdOrderByChunkIndex(UUID organizationId, UUID documentId);

	/**
	 * Deletes all the chunks of a document in one statement, without loading them; their vectors go
	 * with them ({@code ON DELETE CASCADE}). Pending changes are written first, and chunks already
	 * loaded in the persistence context are not detached: callers do not keep any.
	 */
	@Modifying(flushAutomatically = true)
	@Query("DELETE FROM DocumentChunk c WHERE c.organizationId = :organizationId AND c.documentId = :documentId")
	int deleteByOrganizationIdAndDocumentId(@Param("organizationId") UUID organizationId,
			@Param("documentId") UUID documentId);
}
