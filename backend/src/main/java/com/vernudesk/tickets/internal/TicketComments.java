package com.vernudesk.tickets.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationMemberships;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * Comments on the tickets of an organization (VD-S2-04). Every method checks access with
 * {@link OrganizationAccess} first; queries still filter by the organization explicitly.
 *
 * <p>Domain rules (ADR-0006 section 4, VD-042):
 * <ul>
 * <li>Reading or writing comments requires reading the ticket first: {@code tickets:read_all}, or
 * {@code tickets:read_own} as its requester (rule 1). Otherwise the ticket is not found.</li>
 * <li>Public comments need {@code ticket_comments:create_public}; internal notes, both reading and
 * writing, need {@code ticket_comments:internal} (rule 2). Without it the query itself excludes
 * internal notes, so a customer never receives one.</li>
 * <li>The visibility is always explicit in the request, so that an internal note is never
 * published by default.</li>
 * <li>A closed ticket accepts internal notes only. Commenting never changes the status.</li>
 * </ul>
 */
@Service
class TicketComments {

	private final OrganizationAccess access;
	private final OrganizationMemberships memberships;
	private final TicketRepository tickets;
	private final TicketCommentRepository comments;

	TicketComments(OrganizationAccess access, OrganizationMemberships memberships, TicketRepository tickets,
			TicketCommentRepository comments) {
		this.access = access;
		this.memberships = memberships;
		this.tickets = tickets;
		this.comments = comments;
	}

	@Transactional
	public CommentDetails add(UUID organizationId, UUID ticketId, CommentVisibility visibility, String body) {
		Objects.requireNonNull(visibility, "visibility must not be null");
		var member = access.require(organizationId, visibility == CommentVisibility.INTERNAL
				? OrganizationPermission.TICKET_COMMENTS_INTERNAL
				: OrganizationPermission.TICKET_COMMENTS_CREATE_PUBLIC);
		var ticket = tickets.findForShareByOrganizationIdAndId(organizationId, ticketId)
			.filter(candidate -> Tickets.canRead(member, candidate))
			.orElseThrow(TicketProblems::ticketNotFound);
		var comment = comments.saveAndFlush(ticket.comment(member.membershipId(), visibility, body.strip()));
		return detailsOf(comment, namesOf(organizationId, List.of(comment)));
	}

	/** Oldest first; internal notes only with {@code ticket_comments:internal}. */
	@Transactional(readOnly = true)
	public List<CommentDetails> list(UUID organizationId, UUID ticketId) {
		var member = access.requireAny(organizationId, OrganizationPermission.TICKETS_READ_ALL,
				OrganizationPermission.TICKETS_READ_OWN);
		var ticket = tickets.findByOrganizationIdAndId(organizationId, ticketId)
			.filter(candidate -> Tickets.canRead(member, candidate))
			.orElseThrow(TicketProblems::ticketNotFound);
		var visible = visibleComments(member, ticket);
		var names = namesOf(organizationId, visible);
		return visible.stream().map(comment -> detailsOf(comment, names)).toList();
	}

	private List<TicketComment> visibleComments(OrganizationMember member, Ticket ticket) {
		if (member.has(OrganizationPermission.TICKET_COMMENTS_INTERNAL)) {
			return comments.findByOrganizationIdAndTicketIdOrderByCreatedAt(ticket.getOrganizationId(), ticket.getId());
		}
		return comments.findByOrganizationIdAndTicketIdAndVisibilityOrderByCreatedAt(ticket.getOrganizationId(),
				ticket.getId(), CommentVisibility.PUBLIC);
	}

	private Map<UUID, String> namesOf(UUID organizationId, List<TicketComment> visible) {
		return memberships.displayNames(organizationId,
				visible.stream().map(TicketComment::getAuthorMembershipId).toList());
	}

	private static CommentDetails detailsOf(TicketComment comment, Map<UUID, String> names) {
		return new CommentDetails(comment.getId(), comment.getTicketId(), comment.getAuthorMembershipId(),
				names.get(comment.getAuthorMembershipId()), comment.getVisibility(), comment.getBody(),
				comment.getCreatedAt());
	}

	/** A comment as the API returns it: the author by membership and display name. */
	record CommentDetails(UUID id, UUID ticketId, UUID authorMembershipId, String authorName,
			CommentVisibility visibility, String body, Instant createdAt) {
	}
}
