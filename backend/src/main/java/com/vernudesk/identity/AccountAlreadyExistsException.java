package com.vernudesk.identity;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** An account already uses the email address; answered with {@code 409}. */
public class AccountAlreadyExistsException extends ErrorResponseException {

	public AccountAlreadyExistsException() {
		super(HttpStatus.CONFLICT,
				ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "An account already uses this email address."),
				null);
	}
}
