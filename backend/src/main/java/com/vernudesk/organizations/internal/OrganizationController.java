package com.vernudesk.organizations.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.organizations.internal.AccountOrganizations.AccountOrganization;
import com.vernudesk.organizations.internal.OrganizationQueries.Member;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * One organization of the signed-in account (VD-S1-07). The organization comes from the path and
 * is always checked on the server: active membership, active organization and permission.
 */
@RestController
@RequestMapping("/api/organizations/{organizationId}")
@Tag(name = "Organizations")
class OrganizationController {

	private final OrganizationQueries queries;

	OrganizationController(OrganizationQueries queries) {
		this.queries = queries;
	}

	@GetMapping
	@Operation(summary = "Read an organization of the signed-in account",
			description = "Requires organization:read. The role is the account's role in this organization only.")
	@ApiResponse(responseCode = "200", description = "The organization and the account's role in it.")
	@ApiResponse(responseCode = "401", description = "No session.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "Not an active member of an active organization with this id, or no such organization.",
			content = @Content(mediaType = "application/problem+json"))
	AccountOrganization read(@PathVariable UUID organizationId) {
		return queries.read(organizationId);
	}

	@GetMapping("/members")
	@Operation(summary = "List the active members of an organization",
			description = "Requires members:read (OWNER, ADMIN and AGENT). Sorted by display name; no email addresses.")
	@ApiResponse(responseCode = "200", description = "The organization's active members.")
	@ApiResponse(responseCode = "401", description = "No session.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks members:read.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "Not an active member of an active organization with this id, or no such organization.",
			content = @Content(mediaType = "application/problem+json"))
	List<Member> members(@PathVariable UUID organizationId) {
		return queries.members(organizationId);
	}
}
