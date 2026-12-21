package com.vernudesk.tickets.internal;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Support request of a member of an organization (VD-012, VD-S2-01). The requester and the
 * assignee are memberships of the same organization, which the composite foreign keys of
 * {@code V6__tickets.sql} guarantee. A new ticket starts {@code NEW} and unassigned.
 *
 * <p>The entity enforces the life cycle (VD-041): the status moves only along the transitions of
 * {@link TicketStatus}, and a {@code CLOSED} ticket is never changed again. Who may change it, and
 * which memberships may be assigned, is checked by {@link Tickets}. A closed ticket still accepts
 * internal notes, never public comments (VD-042).
 */
@Entity
@Table(schema = "tickets", name = "tickets")
class Ticket {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "organization_id", nullable = false, updatable = false)
	private UUID organizationId;

	@Column(name = "requester_membership_id", nullable = false, updatable = false)
	private UUID requesterMembershipId;

	@Column(name = "assignee_membership_id")
	private UUID assigneeMembershipId;

	@Column(nullable = false, length = 200)
	private String subject;

	@Column(nullable = false)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TicketStatus status;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TicketPriority priority;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Ticket() {
		// For JPA.
	}

	Ticket(UUID organizationId, UUID requesterMembershipId, String subject, String description,
			TicketPriority priority) {
		this.organizationId = Objects.requireNonNull(organizationId, "organizationId must not be null");
		this.requesterMembershipId = Objects.requireNonNull(requesterMembershipId,
				"requesterMembershipId must not be null");
		this.subject = Objects.requireNonNull(subject, "subject must not be null");
		this.description = Objects.requireNonNull(description, "description must not be null");
		this.priority = Objects.requireNonNull(priority, "priority must not be null");
		this.status = TicketStatus.NEW;
	}

	/** Sets or clears the assignee; the caller has checked that it is assignable (VD-S2-03). */
	void assignTo(UUID assigneeMembershipId) {
		requireOpen();
		this.assigneeMembershipId = assigneeMembershipId;
	}

	/** @throws IllegalTicketChangeException if the transition is not allowed (VD-041) */
	void moveTo(TicketStatus target) {
		Objects.requireNonNull(target, "target must not be null");
		requireOpen();
		if (!status.canMoveTo(target)) {
			throw new IllegalTicketChangeException(
					"The ticket cannot move from %s to %s.".formatted(status, target));
		}
		this.status = target;
	}

	void changePriority(TicketPriority priority) {
		Objects.requireNonNull(priority, "priority must not be null");
		requireOpen();
		this.priority = priority;
	}

	/**
	 * A new comment on this ticket. Commenting never changes the status (VD-042).
	 *
	 * @throws IllegalTicketChangeException for a public comment on a closed ticket (VD-042)
	 */
	TicketComment comment(UUID authorMembershipId, CommentVisibility visibility, String body) {
		Objects.requireNonNull(visibility, "visibility must not be null");
		if (status.isFinal() && visibility == CommentVisibility.PUBLIC) {
			throw new IllegalTicketChangeException("Only internal notes can be added to a closed ticket.");
		}
		return new TicketComment(organizationId, id, authorMembershipId, visibility, body);
	}

	/**
	 * Checks that a file with this visibility may be attached (VD-043).
	 *
	 * @throws IllegalTicketChangeException for a public attachment on a closed ticket
	 */
	void requireAcceptsAttachment(CommentVisibility visibility) {
		Objects.requireNonNull(visibility, "visibility must not be null");
		if (status.isFinal() && visibility == CommentVisibility.PUBLIC) {
			throw new IllegalTicketChangeException("On a closed ticket, files can only be attached to internal notes.");
		}
	}

	private void requireOpen() {
		if (status.isFinal()) {
			throw new IllegalTicketChangeException("A closed ticket cannot be changed.");
		}
	}

	UUID getId() {
		return id;
	}

	UUID getOrganizationId() {
		return organizationId;
	}

	UUID getRequesterMembershipId() {
		return requesterMembershipId;
	}

	UUID getAssigneeMembershipId() {
		return assigneeMembershipId;
	}

	String getSubject() {
		return subject;
	}

	String getDescription() {
		return description;
	}

	TicketStatus getStatus() {
		return status;
	}

	TicketPriority getPriority() {
		return priority;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

	Instant getUpdatedAt() {
		return updatedAt;
	}
}
