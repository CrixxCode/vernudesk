package com.vernudesk.tickets.internal;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Comment on a ticket (VD-012, VD-S2-01). {@code INTERNAL} comments are notes for the
 * organization's staff and must never reach the requester (VD-S2-04). Comments are not edited.
 */
@Entity
@Table(schema = "tickets", name = "ticket_comments")
class TicketComment {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "organization_id", nullable = false, updatable = false)
	private UUID organizationId;

	@Column(name = "ticket_id", nullable = false, updatable = false)
	private UUID ticketId;

	@Column(name = "author_membership_id", nullable = false, updatable = false)
	private UUID authorMembershipId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private CommentVisibility visibility;

	@Column(nullable = false, updatable = false)
	private String body;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected TicketComment() {
		// For JPA.
	}

	TicketComment(UUID organizationId, UUID ticketId, UUID authorMembershipId, CommentVisibility visibility,
			String body) {
		this.organizationId = Objects.requireNonNull(organizationId, "organizationId must not be null");
		this.ticketId = Objects.requireNonNull(ticketId, "ticketId must not be null");
		this.authorMembershipId = Objects.requireNonNull(authorMembershipId, "authorMembershipId must not be null");
		this.visibility = Objects.requireNonNull(visibility, "visibility must not be null");
		this.body = Objects.requireNonNull(body, "body must not be null");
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

	UUID getAuthorMembershipId() {
		return authorMembershipId;
	}

	CommentVisibility getVisibility() {
		return visibility;
	}

	String getBody() {
		return body;
	}

	Instant getCreatedAt() {
		return createdAt;
	}
}
