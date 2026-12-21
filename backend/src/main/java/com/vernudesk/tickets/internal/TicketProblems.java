package com.vernudesk.tickets.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Problem responses of the tickets API, with fixed details and no internal data. */
final class TicketProblems {

	private TicketProblems() {
	}

	/**
	 * No such ticket in the organization, or a ticket the member may not read (another customer's).
	 * One answer for both, so a customer cannot learn which ticket ids exist (IDOR).
	 */
	static ErrorResponseException ticketNotFound() {
		return new ErrorResponseException(HttpStatus.NOT_FOUND,
				ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "The ticket was not found."), null);
	}
}
