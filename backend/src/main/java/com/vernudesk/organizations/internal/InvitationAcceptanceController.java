package com.vernudesk.organizations.internal;

import java.util.UUID;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.organizations.internal.InvitationAcceptance.AcceptedInvitation;
import com.vernudesk.organizations.internal.InvitationAcceptance.InvitationPreview;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Invitation endpoints for the invited person (VD-S1-08). Public, because the person may have
 * no account yet; CSRF still applies. The token travels in the body, never in the URL, so it
 * does not end up in access logs.
 */
@RestController
@RequestMapping("/api/invitations")
@Tag(name = "Invitations")
class InvitationAcceptanceController {

	private final InvitationAcceptance acceptance;

	InvitationAcceptanceController(InvitationAcceptance acceptance) {
		this.acceptance = acceptance;
	}

	@PostMapping("/preview")
	@Operation(summary = "Show an invitation before accepting it",
			description = "Public. Organization name, invited email, role, expiry and whether an account already uses "
					+ "the email (then the person must sign in to accept).")
	@ApiResponse(responseCode = "200", description = "The invitation.")
	@ApiResponse(responseCode = "404", description = "Unknown token or organization, or an invitation that was "
			+ "accepted, revoked or expired.", content = @Content(mediaType = "application/problem+json"))
	InvitationPreview preview(@Valid @RequestBody TokenRequest request) {
		return acceptance.preview(request.organizationId(), request.token());
	}

	@PostMapping("/accept")
	@Operation(summary = "Accept an invitation",
			description = "Public. If an account already uses the invited email, the request must come from its "
					+ "session; otherwise displayName and password create the account. Does not sign in.")
	@ApiResponse(responseCode = "200", description = "Accepted: the membership is active.")
	@ApiResponse(responseCode = "400", description = "Missing or invalid name or password for a new account.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "401", description = "An account uses the invited email: sign in with it first.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "Signed in with a different account.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Unknown token or organization, or an invitation that was "
			+ "accepted, revoked or expired.", content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "Already an active member of the organization.",
			content = @Content(mediaType = "application/problem+json"))
	AcceptedInvitation accept(@Valid @RequestBody AcceptRequest request) {
		return acceptance.accept(request.organizationId(), request.token(), request.displayName(), request.password());
	}

	record TokenRequest(@NotNull UUID organizationId, @NotBlank @Size(max = 100) String token) {
	}

	/** {@code displayName} and {@code password} are only used when a new account is created. */
	record AcceptRequest(@NotNull UUID organizationId, @NotBlank @Size(max = 100) String token,
			@Size(max = 200) String displayName, @Size(max = 1024) String password) {
	}
}
