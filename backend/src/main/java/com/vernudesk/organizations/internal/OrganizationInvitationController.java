package com.vernudesk.organizations.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.organizations.internal.OrganizationInvitations.InvitationSummary;
import com.vernudesk.organizations.internal.OrganizationInvitations.IssuedInvitation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Invitations of one organization, managed by its members (VD-S1-08). */
@RestController
@RequestMapping("/api/organizations/{organizationId}/invitations")
@Tag(name = "Invitations")
class OrganizationInvitationController {

	private final OrganizationInvitations invitations;

	OrganizationInvitationController(OrganizationInvitations invitations) {
		this.invitations = invitations;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Invite someone to the organization",
			description = "Requires invitations:manage; inviting an ADMIN also requires members:manage_admins (OWNER). "
					+ "The token and the acceptance link are returned only in this response (provisional until "
					+ "outgoing email exists, VD-037).")
	@ApiResponse(responseCode = "201", description = "The invitation, its token and the link to share.")
	@ApiResponse(responseCode = "400", description = "Invalid email or a role that cannot be invited (OWNER).",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot invite that role.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "Already an active member, or a pending invitation exists.",
			content = @Content(mediaType = "application/problem+json"))
	IssuedInvitation issue(@PathVariable UUID organizationId, @Valid @RequestBody InvitationRequest request) {
		return invitations.issue(organizationId, request.email(), request.role());
	}

	@GetMapping
	@Operation(summary = "List the pending invitations of the organization",
			description = "Requires invitations:read. Newest first; expired ones are shown as EXPIRED. Never includes tokens.")
	@ApiResponse(responseCode = "200", description = "The pending invitations.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks invitations:read.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	List<InvitationSummary> list(@PathVariable UUID organizationId) {
		return invitations.listPending(organizationId);
	}

	@DeleteMapping("/{invitationId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Revoke a pending invitation",
			description = "Requires invitations:manage; revoking an ADMIN invitation also requires members:manage_admins.")
	@ApiResponse(responseCode = "204", description = "Revoked; its link no longer works.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot revoke it.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such invitation in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The invitation is no longer pending.",
			content = @Content(mediaType = "application/problem+json"))
	void revoke(@PathVariable UUID organizationId, @PathVariable UUID invitationId) {
		invitations.revoke(organizationId, invitationId);
	}

	record InvitationRequest(@NotBlank @Email @Size(max = 320) String email, @NotNull MembershipRole role) {
	}
}
