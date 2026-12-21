package com.vernudesk.tickets.internal;

import java.util.Set;

/**
 * Life cycle of a ticket (VD-012) and its allowed transitions (VD-041):
 *
 * <pre>
 * NEW         → IN_PROGRESS, RESOLVED
 * IN_PROGRESS → RESOLVED
 * RESOLVED    → IN_PROGRESS (reopen), CLOSED
 * CLOSED      → nothing: a closed ticket is final
 * </pre>
 */
enum TicketStatus {

	NEW, IN_PROGRESS, RESOLVED, CLOSED;

	/** Whether a ticket in this status may move to {@code target}; never to the same status. */
	boolean canMoveTo(TicketStatus target) {
		return next().contains(target);
	}

	boolean isFinal() {
		return this == CLOSED;
	}

	private Set<TicketStatus> next() {
		return switch (this) {
			case NEW -> Set.of(IN_PROGRESS, RESOLVED);
			case IN_PROGRESS -> Set.of(RESOLVED);
			case RESOLVED -> Set.of(IN_PROGRESS, CLOSED);
			case CLOSED -> Set.of();
		};
	}
}
