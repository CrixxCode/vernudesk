package com.vernudesk.tickets.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Subject to row-level security, like {@link TicketRepository}. */
interface TicketCommentRepository extends JpaRepository<TicketComment, UUID> {

	List<TicketComment> findByOrganizationIdAndTicketIdOrderByCreatedAt(UUID organizationId, UUID ticketId);

	Optional<TicketComment> findByOrganizationIdAndTicketIdAndId(UUID organizationId, UUID ticketId, UUID id);

	List<TicketComment> findByOrganizationIdAndTicketIdAndVisibilityOrderByCreatedAt(UUID organizationId,
			UUID ticketId, CommentVisibility visibility);
}
