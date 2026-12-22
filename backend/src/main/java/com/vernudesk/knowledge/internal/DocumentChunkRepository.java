package com.vernudesk.knowledge.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Subject to row-level security, like {@link KnowledgeDocumentRepository}. */
interface DocumentChunkRepository extends JpaRepository<DocumentChunk, UUID> {

	List<DocumentChunk> findByOrganizationIdAndDocumentIdOrderByChunkIndex(UUID organizationId, UUID documentId);

	long deleteByOrganizationIdAndDocumentId(UUID organizationId, UUID documentId);
}
