package com.vernudesk.organizations;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** The account is an active member, but its role in this organization lacks the permission. */
public class OrganizationAccessDeniedException extends ErrorResponseException {

	public OrganizationAccessDeniedException() {
		super(HttpStatus.FORBIDDEN, ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
				"Your role in this organization does not allow this action."), null);
	}
}
