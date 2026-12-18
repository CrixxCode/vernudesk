package com.vernudesk.organizations.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

/** Subject to row-level security: callers bind the organization context first. */
interface OrganizationInvitationRepository extends JpaRepository<OrganizationInvitation, UUID> {

	List<OrganizationInvitation> findByOrganizationIdAndStatusOrderByCreatedAtDesc(UUID organizationId,
			InvitationStatus status);

	Optional<OrganizationInvitation> findByOrganizationIdAndEmailNormalizedAndStatus(UUID organizationId,
			String emailNormalized, InvitationStatus status);

	/** Pending invitations issued by the platform operator (no inviting membership, VD-023). */
	List<OrganizationInvitation> findByOrganizationIdAndStatusAndInvitedByMembershipIdIsNull(UUID organizationId,
			InvitationStatus status);

	/** Locks the row, so that two concurrent requests cannot both change the same invitation. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<OrganizationInvitation> findForUpdateByOrganizationIdAndId(UUID organizationId, UUID id);

	/** Locks the row, so that an invitation can be accepted only once even under concurrency. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<OrganizationInvitation> findForUpdateByOrganizationIdAndTokenHash(UUID organizationId, byte[] tokenHash);
}
