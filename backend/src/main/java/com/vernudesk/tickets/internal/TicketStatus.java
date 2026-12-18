package com.vernudesk.tickets.internal;

/** Life cycle of a ticket (VD-012). The allowed transitions arrive with VD-S2-03. */
enum TicketStatus {

	NEW, IN_PROGRESS, RESOLVED, CLOSED
}
