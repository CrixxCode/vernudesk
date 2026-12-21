package com.vernudesk.tickets.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.tickets.internal.Tickets.TicketDetails;
import com.vernudesk.tickets.internal.Tickets.TicketSummary;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Tickets of one organization (VD-S2-02). The organization comes from the path and is always
 * checked on the server; the requester is the signed-in member, never a value from the request.
 */
@RestController
@RequestMapping("/api/organizations/{organizationId}/tickets")
@Tag(name = "Tickets")
class TicketController {

	private final Tickets tickets;

	TicketController(Tickets tickets) {
		this.tickets = tickets;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Create a ticket as its requester",
			description = "Requires tickets:create. The ticket starts NEW and unassigned. Choosing the priority "
					+ "requires tickets:update (staff); without it the ticket is created with MEDIUM.")
	@ApiResponse(responseCode = "201", description = "The new ticket.")
	@ApiResponse(responseCode = "400",
			description = "Empty subject or description, too long, or a priority other than LOW, MEDIUM or HIGH.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403",
			description = "The account's role in this organization lacks tickets:create, or chose a priority "
					+ "without tickets:update.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	TicketDetails create(@PathVariable UUID organizationId, @Valid @RequestBody TicketRequest request) {
		return tickets.create(organizationId, request.subject(), request.description(), request.priority());
	}

	@GetMapping
	@Operation(summary = "List the tickets the account can read",
			description = "Requires tickets:read_all (every ticket of the organization) or tickets:read_own "
					+ "(only those the account requested). Newest first; without descriptions.")
	@ApiResponse(responseCode = "200", description = "The visible tickets.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read tickets.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	List<TicketSummary> list(@PathVariable UUID organizationId) {
		return tickets.list(organizationId);
	}

	@GetMapping("/{ticketId}")
	@Operation(summary = "Read a ticket",
			description = "Requires tickets:read_all, or tickets:read_own as the ticket's requester.")
	@ApiResponse(responseCode = "200", description = "The ticket with its description.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read tickets.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such ticket in this organization, a ticket the account may not read, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	TicketDetails read(@PathVariable UUID organizationId, @PathVariable UUID ticketId) {
		return tickets.read(organizationId, ticketId);
	}

	/** The priority is optional: without it the ticket is created with {@code MEDIUM}. */
	record TicketRequest(@NotBlank @Size(max = 200) String subject, @NotBlank @Size(max = 20000) String description,
			TicketPriority priority) {
	}
}
