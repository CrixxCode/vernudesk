package com.vernudesk.tickets.internal;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;

/**
 * Filters and page of a ticket list (VD-S2-07). The parameters arrive as text and are checked
 * here, so a wrong value gets one fixed message instead of a conversion error.
 *
 * @param status which statuses to list
 * @param assignee whose tickets to list
 * @param search text the subject must contain, ignoring case; {@code null} for none
 * @param page zero-based page number
 * @param size tickets per page
 */
record TicketListQuery(StatusFilter status, AssigneeFilter assignee, String search, int page, int size) {

	static final int DEFAULT_SIZE = 25;
	static final int MAX_SIZE = 100;
	static final int MAX_SEARCH = 200;

	/** One status, the open ones (new and in progress) or all of them. */
	enum StatusFilter {

		ALL(EnumSet.allOf(TicketStatus.class)),
		OPEN(EnumSet.of(TicketStatus.NEW, TicketStatus.IN_PROGRESS)),
		NEW(EnumSet.of(TicketStatus.NEW)),
		IN_PROGRESS(EnumSet.of(TicketStatus.IN_PROGRESS)),
		RESOLVED(EnumSet.of(TicketStatus.RESOLVED)),
		CLOSED(EnumSet.of(TicketStatus.CLOSED));

		private final Set<TicketStatus> statuses;

		StatusFilter(Set<TicketStatus> statuses) {
			this.statuses = statuses;
		}
	}

	/** Any ticket, those assigned to the signed-in member, or those without an assignee. */
	enum AssigneeFilter {
		ANYONE, ME, UNASSIGNED
	}

	/** Reads the request parameters; {@code null} means the parameter was not sent. */
	static TicketListQuery parse(String status, String assignee, String search, String page, String size) {
		try {
			var statusFilter = status == null ? StatusFilter.ALL : StatusFilter.valueOf(status);
			var assigneeFilter = assignee == null ? AssigneeFilter.ANYONE : AssigneeFilter.valueOf(assignee);
			var text = search == null || search.isBlank() ? null : search.strip();
			var pageNumber = page == null ? 0 : Integer.parseInt(page);
			var pageSize = size == null ? DEFAULT_SIZE : Integer.parseInt(size);
			if ((text != null && text.length() > MAX_SEARCH) || pageNumber < 0 || pageSize < 1 || pageSize > MAX_SIZE) {
				throw TicketProblems.invalidListQuery();
			}
			return new TicketListQuery(statusFilter, assigneeFilter, text, pageNumber, pageSize);
		}
		catch (IllegalArgumentException exception) {
			// Covers unknown enum names and numbers that do not parse.
			throw TicketProblems.invalidListQuery();
		}
	}

	/** Newest first; the id breaks ties so pages never repeat or skip a ticket. */
	Pageable pageable() {
		return PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
	}

	/**
	 * The filters as one condition, always inside the organization.
	 *
	 * @param organizationId the organization of the list
	 * @param requesterMembershipId only this requester's tickets, or {@code null} for every ticket
	 * @param memberMembershipId the signed-in member, for {@link AssigneeFilter#ME}
	 */
	Specification<Ticket> specification(UUID organizationId, UUID requesterMembershipId, UUID memberMembershipId) {
		return (root, criteria, builder) -> {
			var conditions = new ArrayList<Predicate>();
			conditions.add(builder.equal(root.get("organizationId"), organizationId));
			if (requesterMembershipId != null) {
				conditions.add(builder.equal(root.get("requesterMembershipId"), requesterMembershipId));
			}
			if (status != StatusFilter.ALL) {
				conditions.add(root.get("status").in(status.statuses));
			}
			switch (assignee) {
				case ME -> conditions.add(builder.equal(root.get("assigneeMembershipId"), memberMembershipId));
				case UNASSIGNED -> conditions.add(builder.isNull(root.get("assigneeMembershipId")));
				case ANYONE -> {
				}
			}
			if (search != null) {
				conditions.add(builder.like(builder.lower(root.get("subject")), "%" + escapeLike(search) + "%", '\\'));
			}
			return builder.and(conditions.toArray(Predicate[]::new));
		};
	}

	/** The search is literal text: {@code %}, {@code _} and the escape character match themselves. */
	private static String escapeLike(String text) {
		return text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
