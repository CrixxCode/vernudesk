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

	/**
	 * The membership does not exist, belongs to another organization, is not active or is a
	 * customer. One answer for all of them, so the response does not reveal other organizations'
	 * memberships.
	 */
	static ErrorResponseException invalidAssignee() {
		return new ErrorResponseException(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(
				HttpStatus.BAD_REQUEST, "The assignee must be an active agent, administrator or owner of this organization."),
				null);
	}
}
