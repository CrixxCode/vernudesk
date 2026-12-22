package com.vernudesk.knowledge.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * A change that the life cycle of a knowledge document does not allow, such as editing the text
 * of a PDF or finishing an indexing run that is no longer current. Answered with {@code 409}.
 */
class IllegalDocumentChangeException extends ErrorResponseException {

	IllegalDocumentChangeException(String detail) {
		super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
	}
}
