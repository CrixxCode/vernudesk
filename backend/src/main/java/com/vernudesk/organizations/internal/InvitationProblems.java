package com.vernudesk.organizations.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Problem responses of the invitation flow (VD-S1-08), with fixed details and no internal data. */
final class InvitationProblems {

	private InvitationProblems() {
	}

	/**
	 * Unknown token, wrong organization, or an invitation that was accepted, revoked or expired, or
	 * whose organization is no longer active. One answer for all of them, so the response does not
	 * help guessing tokens or tell why an invitation stopped working.
	 */
	static ErrorResponseException invalidInvitation() {
		return of(HttpStatus.NOT_FOUND, "The invitation is not valid or has expired.");
	}

	static ErrorResponseException invitationNotFound() {
		return of(HttpStatus.NOT_FOUND, "The invitation was not found.");
	}

	static ErrorResponseException roleCannotBeInvited() {
		return of(HttpStatus.BAD_REQUEST, "Invitations can only grant the ADMIN, AGENT or CUSTOMER role.");
	}

	static ErrorResponseException alreadyMember() {
		return of(HttpStatus.CONFLICT, "This person is already an active member of the organization.");
	}

	static ErrorResponseException pendingInvitationExists() {
		return of(HttpStatus.CONFLICT, "A pending invitation already exists for this email address.");
	}

	static ErrorResponseException invitationNotPending() {
		return of(HttpStatus.CONFLICT, "Only a pending invitation can be revoked.");
	}

	static ErrorResponseException signInRequired() {
		return of(HttpStatus.UNAUTHORIZED, "Sign in with the invited account to accept this invitation.");
	}

	static ErrorResponseException invitedToAnotherAccount() {
		return of(HttpStatus.FORBIDDEN, "This invitation is for a different account.");
	}

	private static ErrorResponseException of(HttpStatus status, String detail) {
		return new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, detail), null);
	}
}
