package com.vernudesk.tickets.internal;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Metadata of a file attached to a ticket or to one of its comments (VD-S2-05, ADR-0009). The
 * binary is kept by the storage module under {@link #getStorageKey()}, which clients never see.
 * Without a comment the attachment is public; with one it has the comment's visibility.
 * Attachments are not edited or deleted in the MVP.
 */
@Entity
@Table(schema = "tickets", name = "ticket_attachments")
class TicketAttachment {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "organization_id", nullable = false, updatable = false)
	private UUID organizationId;

	@Column(name = "ticket_id", nullable = false, updatable = false)
	private UUID ticketId;

	@Column(name = "comment_id", updatable = false)
	private UUID commentId;

	@Column(name = "uploader_membership_id", nullable = false, updatable = false)
	private UUID uploaderMembershipId;

	@Column(name = "storage_key", nullable = false, updatable = false, length = 100)
	private String storageKey;

	@Column(name = "original_filename", nullable = false, updatable = false, length = 255)
	private String originalFilename;

	@Column(name = "content_type", nullable = false, updatable = false, length = 100)
	private String contentType;

	@Column(name = "size_bytes", nullable = false, updatable = false)
	private long sizeBytes;

	@Column(nullable = false, updatable = false)
	private byte[] sha256;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected TicketAttachment() {
		// For JPA.
	}

	TicketAttachment(UUID organizationId, UUID ticketId, UUID commentId, UUID uploaderMembershipId, String storageKey,
			AttachmentFile file) {
		this.organizationId = Objects.requireNonNull(organizationId, "organizationId must not be null");
		this.ticketId = Objects.requireNonNull(ticketId, "ticketId must not be null");
		this.commentId = commentId;
		this.uploaderMembershipId = Objects.requireNonNull(uploaderMembershipId,
				"uploaderMembershipId must not be null");
		this.storageKey = Objects.requireNonNull(storageKey, "storageKey must not be null");
		this.originalFilename = file.filename();
		this.contentType = file.type().contentType();
		this.sizeBytes = file.content().length;
		this.sha256 = file.sha256();
	}

	UUID getId() {
		return id;
	}

	UUID getOrganizationId() {
		return organizationId;
	}

	UUID getTicketId() {
		return ticketId;
	}

	UUID getCommentId() {
		return commentId;
	}

	UUID getUploaderMembershipId() {
		return uploaderMembershipId;
	}

	String getStorageKey() {
		return storageKey;
	}

	String getOriginalFilename() {
		return originalFilename;
	}

	String getContentType() {
		return contentType;
	}

	long getSizeBytes() {
		return sizeBytes;
	}

	byte[] getSha256() {
		return sha256.clone();
	}

	Instant getCreatedAt() {
		return createdAt;
	}
}
