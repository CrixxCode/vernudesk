package com.vernudesk.tickets.internal;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static com.vernudesk.tickets.internal.TicketStatus.CLOSED;
import static com.vernudesk.tickets.internal.TicketStatus.IN_PROGRESS;
import static com.vernudesk.tickets.internal.TicketStatus.NEW;
import static com.vernudesk.tickets.internal.TicketStatus.RESOLVED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The life cycle of a ticket (VD-041), without a database. */
class TicketLifecycleTests {

	private static final Map<TicketStatus, Set<TicketStatus>> ALLOWED = Map.of(
			NEW, EnumSet.of(IN_PROGRESS, RESOLVED),
			IN_PROGRESS, EnumSet.of(RESOLVED),
			RESOLVED, EnumSet.of(IN_PROGRESS, CLOSED),
			CLOSED, EnumSet.noneOf(TicketStatus.class));

	@Test
	void onlyTheAgreedTransitionsAreAllowed() {
		for (var from : TicketStatus.values()) {
			for (var to : TicketStatus.values()) {
				assertEquals(ALLOWED.get(from).contains(to), from.canMoveTo(to), from + " -> " + to);
			}
		}
	}

	@Test
	void aTicketGoesFromNewToClosedAndCanBeReopenedWhileResolved() {
		var ticket = newTicket();

		ticket.moveTo(IN_PROGRESS);
		ticket.moveTo(RESOLVED);
		ticket.moveTo(IN_PROGRESS);
		ticket.moveTo(RESOLVED);
		ticket.moveTo(CLOSED);

		assertEquals(CLOSED, ticket.getStatus());
	}

	@Test
	void aDisallowedTransitionLeavesTheTicketAsItWas() {
		var ticket = newTicket();

		var problem = assertThrows(IllegalTicketChangeException.class, () -> ticket.moveTo(CLOSED));

		assertEquals("The ticket cannot move from NEW to CLOSED.", problem.getBody().getDetail());
		assertEquals(NEW, ticket.getStatus());
		assertThrows(IllegalTicketChangeException.class, () -> ticket.moveTo(NEW), "never to the same status");
	}

	@Test
	void aClosedTicketCannotBeChanged() {
		var ticket = newTicket();
		ticket.moveTo(RESOLVED);
		ticket.moveTo(CLOSED);

		for (var status : TicketStatus.values()) {
			assertThrows(IllegalTicketChangeException.class, () -> ticket.moveTo(status));
		}
		assertThrows(IllegalTicketChangeException.class, () -> ticket.assignTo(UUID.randomUUID()));
		assertThrows(IllegalTicketChangeException.class, () -> ticket.assignTo(null));
		assertThrows(IllegalTicketChangeException.class, () -> ticket.changePriority(TicketPriority.HIGH));
		assertEquals(CLOSED, ticket.getStatus());
		assertEquals(TicketPriority.MEDIUM, ticket.getPriority());
		assertNull(ticket.getAssigneeMembershipId());
	}

	@Test
	void assigningDoesNotChangeTheStatus() {
		var ticket = newTicket();
		var agent = UUID.randomUUID();

		ticket.assignTo(agent);

		assertEquals(agent, ticket.getAssigneeMembershipId());
		assertEquals(NEW, ticket.getStatus());
	}

	@Test
	void aClosedTicketRefusesPublicComments() {
		var ticket = newTicket();
		ticket.moveTo(RESOLVED);
		ticket.moveTo(CLOSED);

		var problem = assertThrows(IllegalTicketChangeException.class,
				() -> ticket.comment(UUID.randomUUID(), CommentVisibility.PUBLIC, "Any news?"));

		assertEquals("Only internal notes can be added to a closed ticket.", problem.getBody().getDetail());
	}

	private static Ticket newTicket() {
		return new Ticket(UUID.randomUUID(), UUID.randomUUID(), "Subject", "Description", TicketPriority.MEDIUM);
	}
}
