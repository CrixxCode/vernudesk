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
 * Membership of a global account in one organization, with its own role and status (VD-010).
 * The account is referenced by id only: identity entities are private to that module.
 */
@Entity
@Table(schema = "organizations", name = "organization_memberships")
class OrganizationMembership {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "organization_id", nullable = false, updatable = false)
	private UUID organizationId;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MembershipRole role;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MembershipStatus status;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected OrganizationMembership() {
		// For JPA.
	}

	OrganizationMembership(UUID organizationId, UUID userId, MembershipRole role) {
		this.organizationId = organizationId;
		this.userId = userId;
		this.role = role;
		this.status = MembershipStatus.ACTIVE;
	}

	UUID getId() {
		return id;
	}

	UUID getOrganizationId() {
		return organizationId;
	}

	UUID getUserId() {
		return userId;
	}

	MembershipRole getRole() {
		return role;
	}

	MembershipStatus getStatus() {
		return status;
	}

	void disable() {
		this.status = MembershipStatus.DISABLED;
	}

	/** Brings back a disabled membership with a new role, when its account accepts an invitation. */
	void reactivate(MembershipRole newRole) {
		this.role = newRole;
		this.status = MembershipStatus.ACTIVE;
	}
}
