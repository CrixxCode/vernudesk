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

	/** No such comment on the ticket, or one the member did not write: the same answer for both. */
	static ErrorResponseException commentNotFound() {
		return of(HttpStatus.NOT_FOUND, "The comment was not found.");
	}

	/** No such attachment on the ticket, or one of an internal note the member may not read. */
	static ErrorResponseException attachmentNotFound() {
		return of(HttpStatus.NOT_FOUND, "The attachment was not found.");
	}

	static ErrorResponseException invalidFile() {
		return of(HttpStatus.BAD_REQUEST, "Allowed files: PDF, PNG, JPEG, WebP or UTF-8 text, not empty, "
				+ "with an extension that matches the content.");
	}

	static ErrorResponseException fileTooLarge() {
		return of(HttpStatus.PAYLOAD_TOO_LARGE, "Each file can be at most 10 MB.");
	}

	static ErrorResponseException invalidFileCount() {
		return of(HttpStatus.BAD_REQUEST, "Send between 1 and 5 files per request.");
	}

	/** A list parameter out of range or unknown (VD-S2-07): one fixed message for all of them. */
	static ErrorResponseException invalidListQuery() {
		return of(HttpStatus.BAD_REQUEST, "Invalid list parameters: status is ALL, OPEN, NEW, IN_PROGRESS, RESOLVED or "
				+ "CLOSED; assignee is ANYONE, ME or UNASSIGNED; q has at most 200 characters; page is 0 or more; "
				+ "size is between 1 and 100.");
	}

	private static ErrorResponseException of(HttpStatus status, String detail) {
		return new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, detail), null);
	}
}
