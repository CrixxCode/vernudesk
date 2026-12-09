package com.vernudesk.organizations.internal;

import java.time.Instant;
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
 * Invitation to join an organization (VD-011). Only the SHA-256 hash of the token is stored.
 * The life cycle (issue, accept, expire, revoke) belongs to VD-S1-08.
 */
@Entity
@Table(schema = "organizations", name = "organization_invitations")
class OrganizationInvitation {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "organization_id", nullable = false, updatable = false)
	private UUID organizationId;

	@Column(name = "email_normalized", nullable = false, updatable = false, length = 320)
	private String emailNormalized;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private MembershipRole role;

	/** Null when the platform operator invited the first owner or administrator (VD-023). */
	@Column(name = "invited_by_membership_id", updatable = false)
	private UUID invitedByMembershipId;

	@Column(name = "token_hash", nullable = false, updatable = false)
	private byte[] tokenHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private InvitationStatus status;

	@Column(name = "expires_at", nullable = false, updatable = false)
	private Instant expiresAt;

	@Column(name = "accepted_at")
	private Instant acceptedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected OrganizationInvitation() {
		// For JPA.
	}

	UUID getId() {
		return id;
	}

	UUID getOrganizationId() {
		return organizationId;
	}

	String getEmailNormalized() {
		return emailNormalized;
	}

	MembershipRole getRole() {
		return role;
	}

	UUID getInvitedByMembershipId() {
		return invitedByMembershipId;
	}

	InvitationStatus getStatus() {
		return status;
	}

	Instant getExpiresAt() {
		return expiresAt;
	}

	Instant getAcceptedAt() {
		return acceptedAt;
	}
}
