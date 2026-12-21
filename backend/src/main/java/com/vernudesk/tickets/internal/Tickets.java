package com.vernudesk.tickets.internal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationAccessDeniedException;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * Create, list and read the tickets of an organization (VD-S2-02). Every method checks access
 * with {@link OrganizationAccess} first, which binds the organization's RLS context; queries still
 * filter by the organization explicitly.
 *
 * <p>Domain rules (ADR-0006 section 4, VD-036):
 * <ul>
 * <li>Whoever creates a ticket is its requester; nobody creates tickets on behalf of someone else.</li>
 * <li>{@code tickets:read_all} (staff) reads every ticket of the organization;
 * {@code tickets:read_own} (customers) reads only the tickets it requested. Another customer's
 * ticket is answered as not found.</li>
 * <li>Only a member with {@code tickets:update} (staff) may choose the priority when creating a
 * ticket, because deciding priorities belongs to that permission; everyone else creates it with
 * {@code MEDIUM} (VD-040).</li>
 * </ul>
 */
@Service
class Tickets {

	private final OrganizationAccess access;
	private final TicketRepository tickets;

	Tickets(OrganizationAccess access, TicketRepository tickets) {
		this.access = access;
		this.tickets = tickets;
	}

	@Transactional
	public TicketDetails create(UUID organizationId, String subject, String description, TicketPriority priority) {
		var member = access.require(organizationId, OrganizationPermission.TICKETS_CREATE);
		if (priority != null && !member.has(OrganizationPermission.TICKETS_UPDATE)) {
			throw new OrganizationAccessDeniedException();
		}
		var ticket = tickets.saveAndFlush(new Ticket(organizationId, member.membershipId(), subject.strip(),
				description.strip(), priority == null ? TicketPriority.MEDIUM : priority));
		return detailsOf(ticket);
	}

	/** Newest first: the whole organization with {@code tickets:read_all}, otherwise the member's own. */
	@Transactional(readOnly = true)
	public List<TicketSummary> list(UUID organizationId) {
		var member = requireRead(organizationId);
		var visible = member.has(OrganizationPermission.TICKETS_READ_ALL)
				? tickets.findByOrganizationIdOrderByCreatedAtDesc(organizationId)
				: tickets.findByOrganizationIdAndRequesterMembershipIdOrderByCreatedAtDesc(organizationId,
						member.membershipId());
		return visible.stream().map(Tickets::summaryOf).toList();
	}

	@Transactional(readOnly = true)
	public TicketDetails read(UUID organizationId, UUID ticketId) {
		var member = requireRead(organizationId);
		return tickets.findByOrganizationIdAndId(organizationId, ticketId)
			.filter(ticket -> canRead(member, ticket))
			.map(Tickets::detailsOf)
			.orElseThrow(TicketProblems::ticketNotFound);
	}

	private OrganizationMember requireRead(UUID organizationId) {
		return access.requireAny(organizationId, OrganizationPermission.TICKETS_READ_ALL,
				OrganizationPermission.TICKETS_READ_OWN);
	}

	/** ADR-0006 section 4, rule 1: {@code tickets:read_all}, or {@code tickets:read_own} as the requester. */
	static boolean canRead(OrganizationMember member, Ticket ticket) {
		return member.has(OrganizationPermission.TICKETS_READ_ALL)
				|| (member.has(OrganizationPermission.TICKETS_READ_OWN)
						&& ticket.getRequesterMembershipId().equals(member.membershipId()));
	}

	private static TicketSummary summaryOf(Ticket ticket) {
		return new TicketSummary(ticket.getId(), ticket.getSubject(), ticket.getStatus(), ticket.getPriority(),
				ticket.getRequesterMembershipId(), ticket.getAssigneeMembershipId(), ticket.getCreatedAt(),
				ticket.getUpdatedAt());
	}

	private static TicketDetails detailsOf(Ticket ticket) {
		return new TicketDetails(ticket.getId(), ticket.getSubject(), ticket.getDescription(), ticket.getStatus(),
				ticket.getPriority(), ticket.getRequesterMembershipId(), ticket.getAssigneeMembershipId(),
				ticket.getCreatedAt(), ticket.getUpdatedAt());
	}

	/** A ticket in a list: no description, which can be long. People are referenced by membership. */
	record TicketSummary(UUID id, String subject, TicketStatus status, TicketPriority priority,
			UUID requesterMembershipId, UUID assigneeMembershipId, Instant createdAt, Instant updatedAt) {
	}

	/** One ticket with its description. People are referenced by membership. */
	record TicketDetails(UUID id, String subject, String description, TicketStatus status, TicketPriority priority,
			UUID requesterMembershipId, UUID assigneeMembershipId, Instant createdAt, Instant updatedAt) {
	}
}
