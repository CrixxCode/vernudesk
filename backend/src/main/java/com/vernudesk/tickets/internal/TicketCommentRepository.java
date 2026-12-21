package com.vernudesk.tickets.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Subject to row-level security, like {@link TicketRepository}. */
interface TicketCommentRepository extends JpaRepository<TicketComment, UUID> {

	List<TicketComment> findByOrganizationIdAndTicketIdOrderByCreatedAt(UUID organizationId, UUID ticketId);

	List<TicketComment> findByOrganizationIdAndTicketIdAndVisibilityOrderByCreatedAt(UUID organizationId,
			UUID ticketId, CommentVisibility visibility);
}
