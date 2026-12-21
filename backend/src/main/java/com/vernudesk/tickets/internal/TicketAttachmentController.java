package com.vernudesk.tickets.internal;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.vernudesk.tickets.internal.TicketAttachments.AttachmentDetails;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Attachments of one ticket (VD-S2-05, ADR-0009). Files are only ever sent by the backend, after
 * authorizing the request, and always as a download, never shown inside the application.
 */
@RestController
@RequestMapping("/api/organizations/{organizationId}/tickets/{ticketId}/attachments")
@Tag(name = "Ticket attachments")
class TicketAttachmentController {

	private final TicketAttachments attachments;

	TicketAttachmentController(TicketAttachments attachments) {
		this.attachments = attachments;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Attach files to a ticket or to one of the account's comments",
			description = "Requires ticket_attachments:upload and reading the ticket. Without commentId the files "
					+ "belong to the ticket and are public; with it they take the comment's visibility, and only its "
					+ "author can attach. 1 to 5 files, at most 10 MB each: PDF, PNG, JPEG, WebP or UTF-8 text, "
					+ "detected from the content, with a matching extension. A closed ticket accepts files on "
					+ "internal notes only.")
	@ApiResponse(responseCode = "201", description = "The new attachments.")
	@ApiResponse(responseCode = "400", description = "No files, more than 5, or a file that is empty or not allowed.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot upload files.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such ticket or comment, one the account may not use, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "A public attachment on a closed ticket.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "413", description = "A file larger than 10 MB.",
			content = @Content(mediaType = "application/problem+json"))
	List<AttachmentDetails> upload(@PathVariable UUID organizationId, @PathVariable UUID ticketId,
			@RequestPart("files") List<MultipartFile> files, @RequestParam(required = false) UUID commentId) {
		return attachments.upload(organizationId, ticketId, commentId, files);
	}

	@GetMapping
	@Operation(summary = "List the attachments of a ticket",
			description = "Requires reading the ticket. Oldest first. Attachments of internal notes are included "
					+ "only with ticket_comments:internal.")
	@ApiResponse(responseCode = "200", description = "The attachments the account may see.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read tickets.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such ticket in this organization, a ticket the account may not read, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	List<AttachmentDetails> list(@PathVariable UUID organizationId, @PathVariable UUID ticketId) {
		return attachments.list(organizationId, ticketId);
	}

	@GetMapping("/{attachmentId}/content")
	@Operation(summary = "Download an attachment",
			description = "Requires ticket_attachments:download and reading the ticket; attachments of internal "
					+ "notes also require ticket_comments:internal. Always sent as a download.")
	@ApiResponse(responseCode = "200", description = "The file.")
	@ApiResponse(responseCode = "403",
			description = "The account's role in this organization cannot download attachments.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such attachment, one the account may not read, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	ResponseEntity<InputStreamResource> download(@PathVariable UUID organizationId, @PathVariable UUID ticketId,
			@PathVariable UUID attachmentId) {
		var file = attachments.download(organizationId, ticketId, attachmentId);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.contentLength(file.sizeBytes())
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(file.filename(), StandardCharsets.UTF_8).build().toString())
			.header("X-Content-Type-Options", "nosniff")
			.header(HttpHeaders.CACHE_CONTROL, "private, no-store")
			.body(new InputStreamResource(file.content()));
	}
}
