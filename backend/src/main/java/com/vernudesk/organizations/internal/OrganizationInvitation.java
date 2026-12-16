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
 * Invitation to join an organization (VD-011, VD-S1-08). Only the SHA-256 hash of the token is
 * stored. Life cycle: {@code PENDING} until it is accepted, revoked or found expired; the other
 * states are final. {@code EXPIRED} is written lazily, when a new invitation for the same address
 * replaces it (ADR-0004).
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

	OrganizationInvitation(UUID organizationId, String emailNormalized, MembershipRole role,
			UUID invitedByMembershipId, byte[] tokenHash, Instant expiresAt) {
		this.organizationId = organizationId;
		this.emailNormalized = emailNormalized;
		this.role = role;
		this.invitedByMembershipId = invitedByMembershipId;
		this.tokenHash = tokenHash.clone();
		this.status = InvitationStatus.PENDING;
		this.expiresAt = expiresAt;
	}

	/** Pending and not yet expired at the given instant: the only state that can be accepted. */
	boolean isUsableAt(Instant now) {
		return status == InvitationStatus.PENDING && now.isBefore(expiresAt);
	}

	boolean isPending() {
		return status == InvitationStatus.PENDING;
	}

	void accept(Instant now) {
		requirePending();
		this.status = InvitationStatus.ACCEPTED;
		this.acceptedAt = now;
	}

	void revoke() {
		requirePending();
		this.status = InvitationStatus.REVOKED;
	}

	void expire() {
		requirePending();
		this.status = InvitationStatus.EXPIRED;
	}

	private void requirePending() {
		if (status != InvitationStatus.PENDING) {
			throw new IllegalStateException("Only a pending invitation can change state");
		}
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

	Instant getCreatedAt() {
		return createdAt;
	}
}
