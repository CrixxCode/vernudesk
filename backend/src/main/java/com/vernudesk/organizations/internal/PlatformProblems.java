package com.vernudesk.organizations.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Problem responses of the platform operator's actions (VD-S1-04), with fixed details. */
final class PlatformProblems {

	private PlatformProblems() {
	}

	static ErrorResponseException permissionDenied() {
		return of(HttpStatus.FORBIDDEN, "Your account does not have the platform permission for this action.");
	}

	static ErrorResponseException slugTaken() {
		return of(HttpStatus.CONFLICT, "Another organization already uses this slug.");
	}

	/** Unknown id or an organization that is not active: the operator only invites into active ones. */
	static ErrorResponseException organizationNotFound() {
		return of(HttpStatus.NOT_FOUND, "No active organization with this id.");
	}

	static ErrorResponseException firstAdminExists() {
		return of(HttpStatus.CONFLICT,
				"The organization already has an active owner or administrator, who invites everyone else.");
	}

	static ErrorResponseException notAFirstAdminRole() {
		return of(HttpStatus.BAD_REQUEST, "The first invitation can only grant the OWNER or ADMIN role.");
	}

	private static ErrorResponseException of(HttpStatus status, String detail) {
		return new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, detail), null);
	}
}
