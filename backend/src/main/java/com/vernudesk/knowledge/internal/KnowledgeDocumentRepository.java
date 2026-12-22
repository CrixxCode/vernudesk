package com.vernudesk.knowledge.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

/**
 * Subject to row-level security: it only returns rows of the organization bound to the current
 * transaction. Queries still filter by organization, as defence in depth.
 */
interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, UUID> {

	Optional<KnowledgeDocument> findByOrganizationIdAndId(UUID organizationId, UUID id);

	List<KnowledgeDocument> findByOrganizationIdOrderByUpdatedAtDesc(UUID organizationId);

	/** What the staff read: published documents of any visibility (VD-S3-03). */
	List<KnowledgeDocument> findByOrganizationIdAndPublicationStatusOrderByUpdatedAtDesc(UUID organizationId,
			PublicationStatus publicationStatus);

	/** What customers read: published documents shared with them (VD-S3-03). */
	List<KnowledgeDocument> findByOrganizationIdAndPublicationStatusAndVisibilityOrderByUpdatedAtDesc(
			UUID organizationId, PublicationStatus publicationStatus, DocumentVisibility visibility);

	/**
	 * Reads the document and locks its row ({@code SELECT ... FOR UPDATE}) until the transaction
	 * ends: concurrent changes apply one after the other, so replacing or deleting a file always
	 * acts on the file that the row refers to at that moment.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<KnowledgeDocument> findForUpdateByOrganizationIdAndId(UUID organizationId, UUID id);
}
