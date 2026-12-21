package com.vernudesk.tickets.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * A change that the ticket's current status does not allow (VD-041): a transition outside the
 * life cycle, or any change to a closed ticket. Answered with {@code 409}.
 */
class IllegalTicketChangeException extends ErrorResponseException {

	IllegalTicketChangeException(String detail) {
		super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
	}
}
