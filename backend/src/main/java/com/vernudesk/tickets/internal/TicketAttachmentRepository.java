package com.vernudesk.tickets.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Subject to row-level security, like {@link TicketRepository}. */
interface TicketAttachmentRepository extends JpaRepository<TicketAttachment, UUID> {

	List<TicketAttachment> findByOrganizationIdAndTicketIdOrderByCreatedAt(UUID organizationId, UUID ticketId);

	Optional<TicketAttachment> findByOrganizationIdAndTicketIdAndId(UUID organizationId, UUID ticketId, UUID id);
}
