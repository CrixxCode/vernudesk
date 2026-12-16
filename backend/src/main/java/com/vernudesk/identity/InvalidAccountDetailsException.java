package com.vernudesk.identity;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Display name or password rejected when creating an account; answered with {@code 400}. */
public class InvalidAccountDetailsException extends ErrorResponseException {

	public InvalidAccountDetailsException(String detail) {
		super(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail), null);
	}
}
