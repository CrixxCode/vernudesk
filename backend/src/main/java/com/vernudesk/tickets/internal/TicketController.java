package com.vernudesk.tickets.internal;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.tickets.internal.Tickets.TicketDetails;
import com.vernudesk.tickets.internal.Tickets.TicketPage;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Tickets of one organization (VD-S2-02, VD-S2-03). The organization comes from the path and is always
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
	@Operation(summary = "List the tickets the account can read, one page at a time",
			description = "Requires tickets:read_all (every ticket of the organization) or tickets:read_own "
					+ "(only those the account requested). Newest first; without descriptions. Filters: status "
					+ "(ALL by default, OPEN = NEW and IN_PROGRESS, or one status), assignee (ANYONE by default, ME or "
					+ "UNASSIGNED) and q (text in the subject, ignoring case). Pages start at 0 and hold 25 tickets "
					+ "unless size says otherwise (1 to 100).")
	@ApiResponse(responseCode = "200", description = "The page, with the totals of the filtered list.")
	@ApiResponse(responseCode = "400", description = "An unknown filter value or a page out of range.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read tickets.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	TicketPage list(@PathVariable UUID organizationId, @RequestParam(required = false) String status,
			@RequestParam(required = false) String assignee, @RequestParam(required = false) String q,
			@RequestParam(required = false) String page, @RequestParam(required = false) String size) {
		return tickets.list(organizationId, TicketListQuery.parse(status, assignee, q, page, size));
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

	@PutMapping("/{ticketId}/assignee")
	@Operation(summary = "Assign the ticket",
			description = "Requires tickets:assign. Only to an active AGENT, ADMIN or OWNER of this organization; "
					+ "the status does not change. Assigning the current assignee again changes nothing.")
	@ApiResponse(responseCode = "200", description = "The ticket with its assignee.")
	@ApiResponse(responseCode = "400",
			description = "The membership is not an active agent, administrator or owner of this organization.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks tickets:assign.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such ticket in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The ticket is closed.",
			content = @Content(mediaType = "application/problem+json"))
	TicketDetails assign(@PathVariable UUID organizationId, @PathVariable UUID ticketId,
			@Valid @RequestBody AssigneeRequest request) {
		return tickets.assign(organizationId, ticketId, request.membershipId());
	}

	@DeleteMapping("/{ticketId}/assignee")
	@Operation(summary = "Leave the ticket unassigned", description = "Requires tickets:assign.")
	@ApiResponse(responseCode = "200", description = "The ticket without an assignee.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks tickets:assign.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such ticket in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The ticket is closed.",
			content = @Content(mediaType = "application/problem+json"))
	TicketDetails unassign(@PathVariable UUID organizationId, @PathVariable UUID ticketId) {
		return tickets.unassign(organizationId, ticketId);
	}

	@PutMapping("/{ticketId}/status")
	@Operation(summary = "Change the status of the ticket",
			description = "Requires tickets:update. Allowed: NEW to IN_PROGRESS or RESOLVED; IN_PROGRESS to RESOLVED; "
					+ "RESOLVED to IN_PROGRESS (reopen) or CLOSED. A closed ticket is final. Asking for the current "
					+ "status changes nothing.")
	@ApiResponse(responseCode = "200", description = "The ticket with its new status.")
	@ApiResponse(responseCode = "400", description = "Missing or unknown status.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks tickets:update.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such ticket in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The transition is not allowed, or the ticket is closed.",
			content = @Content(mediaType = "application/problem+json"))
	TicketDetails changeStatus(@PathVariable UUID organizationId, @PathVariable UUID ticketId,
			@Valid @RequestBody StatusRequest request) {
		return tickets.changeStatus(organizationId, ticketId, request.status());
	}

	@PutMapping("/{ticketId}/priority")
	@Operation(summary = "Change the priority of the ticket", description = "Requires tickets:update.")
	@ApiResponse(responseCode = "200", description = "The ticket with its new priority.")
	@ApiResponse(responseCode = "400", description = "Missing priority, or other than LOW, MEDIUM or HIGH.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks tickets:update.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such ticket in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The ticket is closed.",
			content = @Content(mediaType = "application/problem+json"))
	TicketDetails changePriority(@PathVariable UUID organizationId, @PathVariable UUID ticketId,
			@Valid @RequestBody PriorityRequest request) {
		return tickets.changePriority(organizationId, ticketId, request.priority());
	}

	/** The priority is optional: without it the ticket is created with {@code MEDIUM}. */
	record TicketRequest(@NotBlank @Size(max = 200) String subject, @NotBlank @Size(max = 20000) String description,
			TicketPriority priority) {
	}

	record AssigneeRequest(@NotNull UUID membershipId) {
	}

	record StatusRequest(@NotNull TicketStatus status) {
	}

	record PriorityRequest(@NotNull TicketPriority priority) {
	}
}
