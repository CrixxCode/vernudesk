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

import com.vernudesk.tickets.internal.TicketComments.CommentDetails;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Comments on one ticket (VD-S2-04). The author is the signed-in member; customers never see
 * internal notes.
 */
@RestController
@RequestMapping("/api/organizations/{organizationId}/tickets/{ticketId}/comments")
@Tag(name = "Ticket comments")
class TicketCommentController {

	private final TicketComments comments;

	TicketCommentController(TicketComments comments) {
		this.comments = comments;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Comment on a ticket",
			description = "PUBLIC requires ticket_comments:create_public; INTERNAL requires ticket_comments:internal "
					+ "(staff). The account must be able to read the ticket. A closed ticket accepts internal notes "
					+ "only. Commenting never changes the status.")
	@ApiResponse(responseCode = "201", description = "The new comment.")
	@ApiResponse(responseCode = "400", description = "Empty or too long body, or missing or unknown visibility.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403",
			description = "The account's role in this organization cannot write comments of that visibility.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such ticket in this organization, a ticket the account may not read, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "A public comment on a closed ticket.",
			content = @Content(mediaType = "application/problem+json"))
	CommentDetails add(@PathVariable UUID organizationId, @PathVariable UUID ticketId,
			@Valid @RequestBody CommentRequest request) {
		return comments.add(organizationId, ticketId, request.visibility(), request.body());
	}

	@GetMapping
	@Operation(summary = "List the comments of a ticket",
			description = "Requires reading the ticket (tickets:read_all, or tickets:read_own as its requester). "
					+ "Oldest first. Internal notes are included only with ticket_comments:internal.")
	@ApiResponse(responseCode = "200", description = "The comments the account may read.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read tickets.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such ticket in this organization, a ticket the account may not read, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	List<CommentDetails> list(@PathVariable UUID organizationId, @PathVariable UUID ticketId) {
		return comments.list(organizationId, ticketId);
	}

	/** The visibility is required, so that an internal note is never published by default. */
	record CommentRequest(@NotBlank @Size(max = 20000) String body, @NotNull CommentVisibility visibility) {
	}
}
