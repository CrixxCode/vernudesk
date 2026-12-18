package com.vernudesk.tickets.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Subject to row-level security: callers obtain access with {@code OrganizationAccess.require},
 * which binds the organization context, and still filter by organization explicitly.
 */
interface TicketRepository extends JpaRepository<Ticket, UUID> {

	List<Ticket> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
