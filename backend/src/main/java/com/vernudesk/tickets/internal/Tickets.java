package com.vernudesk.tickets.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationAccessDeniedException;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationMemberships;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * Create, list, read, assign and move the tickets of an organization (VD-S2-02, VD-S2-03). Every method checks access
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
 * <li>{@code tickets:assign} assigns a ticket only to an active {@code AGENT}, {@code ADMIN} or
 * {@code OWNER} membership of the same organization (ADR-0006 section 4, rule 3). Assigning does
 * not change the status (VD-041).</li>
 * <li>{@code tickets:update} changes the status along the life cycle of {@link TicketStatus} and
 * the priority (VD-041, VD-040). Customers have neither permission (VD-036).</li>
 * <li>A closed ticket is never changed. Asking for the value a ticket already has changes nothing
 * and succeeds, so that repeating a request is harmless.</li>
 * </ul>
 */
@Service
class Tickets {

	/** Roles that may be assigned a ticket (ADR-0006 section 4, rule 3). */
	private static final Set<String> ASSIGNABLE_ROLES = Set.of("OWNER", "ADMIN", "AGENT");

	private final OrganizationAccess access;
	private final OrganizationMemberships memberships;
	private final TicketRepository tickets;

	Tickets(OrganizationAccess access, OrganizationMemberships memberships, TicketRepository tickets) {
		this.access = access;
		this.memberships = memberships;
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
		return detailsOf(ticket, namesOf(organizationId, List.of(ticket)));
	}

	/**
	 * One page of the tickets the member can read, newest first (VD-S2-07): the whole organization
	 * with {@code tickets:read_all}, otherwise the member's own. The filters only narrow that set.
	 */
	@Transactional(readOnly = true)
	public TicketPage list(UUID organizationId, TicketListQuery query) {
		var member = requireRead(organizationId);
		var onlyRequester = member.has(OrganizationPermission.TICKETS_READ_ALL) ? null : member.membershipId();
		var page = tickets.findAll(query.specification(organizationId, onlyRequester, member.membershipId()),
				query.pageable());
		var names = namesOf(organizationId, page.getContent());
		return new TicketPage(page.getContent().stream().map(ticket -> summaryOf(ticket, names)).toList(),
				query.page(), query.size(), page.getTotalElements(), page.getTotalPages());
	}

	@Transactional(readOnly = true)
	public TicketDetails read(UUID organizationId, UUID ticketId) {
		var member = requireRead(organizationId);
		var ticket = tickets.findByOrganizationIdAndId(organizationId, ticketId)
			.filter(candidate -> canRead(member, candidate))
			.orElseThrow(TicketProblems::ticketNotFound);
		return detailsOf(ticket, namesOf(organizationId, List.of(ticket)));
	}

	/** Assigns the ticket to a staff membership of the organization ({@code tickets:assign}). */
	@Transactional
	public TicketDetails assign(UUID organizationId, UUID ticketId, UUID assigneeMembershipId) {
		Objects.requireNonNull(assigneeMembershipId, "assigneeMembershipId must not be null");
		var member = access.require(organizationId, OrganizationPermission.TICKETS_ASSIGN);
		var ticket = lockReadable(member, ticketId);
		if (!assigneeMembershipId.equals(ticket.getAssigneeMembershipId())) {
			var assignable = memberships.findActive(organizationId, assigneeMembershipId)
				.filter(membership -> ASSIGNABLE_ROLES.contains(membership.role()))
				.isPresent();
			if (!assignable) {
				throw TicketProblems.invalidAssignee();
			}
			ticket.assignTo(assigneeMembershipId);
		}
		return saved(ticket);
	}

	/** Leaves the ticket without an assignee ({@code tickets:assign}). */
	@Transactional
	public TicketDetails unassign(UUID organizationId, UUID ticketId) {
		var member = access.require(organizationId, OrganizationPermission.TICKETS_ASSIGN);
		var ticket = lockReadable(member, ticketId);
		if (ticket.getAssigneeMembershipId() != null) {
			ticket.assignTo(null);
		}
		return saved(ticket);
	}

	/** Moves the ticket along its life cycle ({@code tickets:update}, VD-041). */
	@Transactional
	public TicketDetails changeStatus(UUID organizationId, UUID ticketId, TicketStatus status) {
		Objects.requireNonNull(status, "status must not be null");
		var member = access.require(organizationId, OrganizationPermission.TICKETS_UPDATE);
		var ticket = lockReadable(member, ticketId);
		if (ticket.getStatus() != status) {
			ticket.moveTo(status);
		}
		return saved(ticket);
	}

	/** Changes the priority of an open ticket ({@code tickets:update}, VD-040). */
	@Transactional
	public TicketDetails changePriority(UUID organizationId, UUID ticketId, TicketPriority priority) {
		Objects.requireNonNull(priority, "priority must not be null");
		var member = access.require(organizationId, OrganizationPermission.TICKETS_UPDATE);
		var ticket = lockReadable(member, ticketId);
		if (ticket.getPriority() != priority) {
			ticket.changePriority(priority);
		}
		return saved(ticket);
	}

	/** The ticket, locked for the rest of the transaction, if it exists and the member can read it. */
	private Ticket lockReadable(OrganizationMember member, UUID ticketId) {
		return tickets.findForUpdateByOrganizationIdAndId(member.organizationId(), ticketId)
			.filter(ticket -> canRead(member, ticket))
			.orElseThrow(TicketProblems::ticketNotFound);
	}

	/** Flushes first, so that the response carries the new {@code updatedAt}. */
	private TicketDetails saved(Ticket ticket) {
		tickets.flush();
		return detailsOf(ticket, namesOf(ticket.getOrganizationId(), List.of(ticket)));
	}

	/** Display names of the requesters and assignees, in one query for the whole list. */
	private Map<UUID, String> namesOf(UUID organizationId, Collection<Ticket> visible) {
		var ids = visible.stream()
			.flatMap(ticket -> Stream.of(ticket.getRequesterMembershipId(),
					ticket.getAssigneeMembershipId()))
			.filter(Objects::nonNull)
			.toList();
		return memberships.displayNames(organizationId, ids);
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

	private static TicketSummary summaryOf(Ticket ticket, Map<UUID, String> names) {
		return new TicketSummary(ticket.getId(), ticket.getSubject(), ticket.getStatus(), ticket.getPriority(),
				ticket.getRequesterMembershipId(), names.get(ticket.getRequesterMembershipId()),
				ticket.getAssigneeMembershipId(), nameOf(names, ticket.getAssigneeMembershipId()),
				ticket.getCreatedAt(), ticket.getUpdatedAt());
	}

	private static TicketDetails detailsOf(Ticket ticket, Map<UUID, String> names) {
		return new TicketDetails(ticket.getId(), ticket.getSubject(), ticket.getDescription(), ticket.getStatus(),
				ticket.getPriority(), ticket.getRequesterMembershipId(), names.get(ticket.getRequesterMembershipId()),
				ticket.getAssigneeMembershipId(), nameOf(names, ticket.getAssigneeMembershipId()),
				ticket.getCreatedAt(), ticket.getUpdatedAt());
	}

	private static String nameOf(Map<UUID, String> names, UUID membershipId) {
		return membershipId == null ? null : names.get(membershipId);
	}

	/**
	 * A ticket in a list: no description, which can be long. People are referenced by membership,
	 * with their display name for the interface (VD-S2-06).
	 */
	record TicketSummary(UUID id, String subject, TicketStatus status, TicketPriority priority,
			UUID requesterMembershipId, String requesterName, UUID assigneeMembershipId, String assigneeName,
			Instant createdAt, Instant updatedAt) {
	}

	/** One page of a ticket list, with the totals of the whole filtered list. */
	record TicketPage(List<TicketSummary> items, int page, int size, long totalItems, int totalPages) {
	}

	/** One ticket with its description, and the display names of its requester and assignee. */
	record TicketDetails(UUID id, String subject, String description, TicketStatus status, TicketPriority priority,
			UUID requesterMembershipId, String requesterName, UUID assigneeMembershipId, String assigneeName,
			Instant createdAt, Instant updatedAt) {
	}
}
