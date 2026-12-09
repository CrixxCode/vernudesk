package com.vernudesk.organizations.internal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.organizations.internal.AccountOrganizations.AccountOrganization;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Organizations of the signed-in account (VD-S1-06). The account always comes from the session. */
@RestController
@RequestMapping("/api/organizations")
@Tag(name = "Organizations")
class AccountOrganizationsController {

	private final AccountOrganizations accountOrganizations;

	AccountOrganizationsController(AccountOrganizations accountOrganizations) {
		this.accountOrganizations = accountOrganizations;
	}

	@GetMapping
	@Operation(summary = "List the organizations of the signed-in account",
			description = "Active memberships in active organizations, sorted by name. Each role applies only to "
					+ "its own organization.")
	@ApiResponse(responseCode = "200", description = "The account's organizations; empty if it has none.")
	@ApiResponse(responseCode = "401", description = "No session.",
			content = @Content(mediaType = "application/problem+json"))
	List<AccountOrganization> list() {
		return accountOrganizations.listForAuthenticatedAccount();
	}
}
