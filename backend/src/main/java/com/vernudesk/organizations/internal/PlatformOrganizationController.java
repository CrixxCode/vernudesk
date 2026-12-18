package com.vernudesk.organizations.internal;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.organizations.internal.OrganizationInvitations.IssuedInvitation;
import com.vernudesk.organizations.internal.PlatformOrganizations.CreatedOrganization;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Internal API of the platform operator (VD-S1-04, VD-038): onboarding of organizations. There is
 * no screen for it yet; the operator uses it from Swagger UI or another HTTP client, with a
 * session and the CSRF token like any other request.
 */
@RestController
@RequestMapping("/api/platform/organizations")
@Tag(name = "Platform")
class PlatformOrganizationController {

	private final PlatformOrganizations platform;

	PlatformOrganizationController(PlatformOrganizations platform) {
		this.platform = platform;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Create an organization",
			description = "Requires the platform permission tenants:create. The organization starts ACTIVE and "
					+ "without members; the operator does not become a member.")
	@ApiResponse(responseCode = "201", description = "The new organization's metadata.")
	@ApiResponse(responseCode = "400", description = "Invalid slug or name.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account lacks tenants:create.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The slug is already in use.",
			content = @Content(mediaType = "application/problem+json"))
	CreatedOrganization create(@Valid @RequestBody OrganizationRequest request) {
		return platform.create(request.slug(), request.name());
	}

	@PostMapping("/{organizationId}/first-admin-invitation")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Invite the first owner or administrator",
			description = "Requires the platform permission tenants:invite_first_admin. Only while the organization "
					+ "has no active OWNER or ADMIN; replaces the pending invitations the operator issued before. "
					+ "The token and the acceptance link are returned only in this response (VD-037).")
	@ApiResponse(responseCode = "201", description = "The invitation, its token and the link to share.")
	@ApiResponse(responseCode = "400", description = "Invalid email, or a role other than OWNER or ADMIN.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account lacks tenants:invite_first_admin.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409",
			description = "The organization already has an active OWNER or ADMIN, the person is already a member, "
					+ "or a member's pending invitation exists for the address.",
			content = @Content(mediaType = "application/problem+json"))
	IssuedInvitation inviteFirstAdmin(@PathVariable UUID organizationId,
			@Valid @RequestBody FirstAdminInvitationRequest request) {
		return platform.inviteFirstAdmin(organizationId, request.email(), request.role());
	}

	/** The slug follows {@code ck_organizations_slug}: lowercase letters, digits and inner hyphens. */
	record OrganizationRequest(
			@NotNull @Pattern(regexp = "^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$") String slug,
			@NotBlank @Size(max = 200) String name) {
	}

	record FirstAdminInvitationRequest(@NotBlank @Email @Size(max = 320) String email, @NotNull MembershipRole role) {
	}
}
