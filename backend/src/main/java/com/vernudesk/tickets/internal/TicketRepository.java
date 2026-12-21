package com.vernudesk.tickets.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

/**
 * Subject to row-level security: callers obtain access with {@code OrganizationAccess.require},
 * which binds the organization context, and still filter by organization explicitly.
 */
interface TicketRepository extends JpaRepository<Ticket, UUID> {

	List<Ticket> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

	List<Ticket> findByOrganizationIdAndRequesterMembershipIdOrderByCreatedAtDesc(UUID organizationId,
			UUID requesterMembershipId);

	Optional<Ticket> findByOrganizationIdAndId(UUID organizationId, UUID id);

	/**
	 * Locks the row, so that concurrent changes are applied one after another and each one checks
	 * the status left by the previous one (a closed ticket stays closed).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Ticket> findForUpdateByOrganizationIdAndId(UUID organizationId, UUID id);

	/**
	 * Shared lock ({@code FOR SHARE}): comments on the same ticket do not wait for each other, but
	 * a status change waits for them, so a public comment cannot slip in while the ticket closes.
	 */
	@Lock(LockModeType.PESSIMISTIC_READ)
	Optional<Ticket> findForShareByOrganizationIdAndId(UUID organizationId, UUID id);
}
