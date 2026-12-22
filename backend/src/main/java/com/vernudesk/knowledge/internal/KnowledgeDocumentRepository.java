package com.vernudesk.knowledge.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Subject to row-level security: it only returns rows of the organization bound to the current
 * transaction. Queries still filter by organization, as defence in depth.
 */
interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, UUID> {

	Optional<KnowledgeDocument> findByOrganizationIdAndId(UUID organizationId, UUID id);

	List<KnowledgeDocument> findByOrganizationIdOrderByUpdatedAtDesc(UUID organizationId);
}
