package com.vernudesk.organizations;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * The account is not an active member of an active organization with the requested id. Answered
 * with {@code 404} and a fixed detail, so the response does not reveal whether the organization
 * exists.
 */
public class OrganizationNotFoundException extends ErrorResponseException {

	public OrganizationNotFoundException() {
		super(HttpStatus.NOT_FOUND,
				ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "The organization was not found."), null);
	}
}
