package com.vernudesk.knowledge.internal;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.vernudesk.knowledge.internal.KnowledgeDocuments.DocumentDetails;
import com.vernudesk.knowledge.internal.KnowledgeDocuments.DocumentSummary;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * The knowledge base of one organization: managed by its owners and administrators (VD-S3-02)
 * and read by every member as visibility and publication allow (VD-S3-03). The organization comes
 * from the path and is always checked on the server; the creator is the signed-in member. Files
 * are only ever sent by the backend, as a download.
 */
@RestController
@RequestMapping("/api/organizations/{organizationId}/knowledge")
@Tag(name = "Knowledge base")
class KnowledgeDocumentController {

	private final KnowledgeDocuments documents;

	KnowledgeDocumentController(KnowledgeDocuments documents) {
		this.documents = documents;
	}

	@PostMapping("/articles")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Write an article",
			description = "Requires knowledge:manage. The article starts as a draft waiting to be indexed, INTERNAL "
					+ "unless visibility says SHARED_WITH_CUSTOMERS.")
	@ApiResponse(responseCode = "201", description = "The new article.")
	@ApiResponse(responseCode = "400",
			description = "A title outside 1 to 200 characters, a text outside 1 to 100000, or an unknown visibility.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks knowledge:manage.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	DocumentDetails createArticle(@PathVariable UUID organizationId, @Valid @RequestBody ArticleRequest request) {
		return documents.createArticle(organizationId, request.title(), request.body(), request.visibility());
	}

	@PostMapping(path = "/pdfs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Upload a PDF",
			description = "Requires knowledge:manage. One file of at most 20 MB, with a .pdf name and PDF content. "
					+ "Without a title, the file's name is used. The document starts as a draft waiting to be "
					+ "indexed, INTERNAL unless visibility says SHARED_WITH_CUSTOMERS.")
	@ApiResponse(responseCode = "201", description = "The new document.")
	@ApiResponse(responseCode = "400",
			description = "No file, an empty file, not a PDF, a title outside 1 to 200 characters or an unknown "
					+ "visibility.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks knowledge:manage.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "413", description = "A file larger than 20 MB.",
			content = @Content(mediaType = "application/problem+json"))
	DocumentDetails uploadPdf(@PathVariable UUID organizationId, @RequestPart("file") MultipartFile file,
			@RequestParam(required = false) String title, @RequestParam(required = false) DocumentVisibility visibility) {
		return documents.uploadPdf(organizationId, file, title, visibility);
	}

	@GetMapping("/documents")
	@Operation(summary = "List the documents the account can read",
			description = "Most recently changed first, without their texts. knowledge:manage lists the whole "
					+ "library, drafts included, with the indexing status and the creator; knowledge:read_internal "
					+ "lists published documents of any visibility; knowledge:read_shared only published documents "
					+ "shared with customers. Without knowledge:manage, indexingStatus and the creator are null.")
	@ApiResponse(responseCode = "200", description = "The documents.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read knowledge.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	List<DocumentSummary> list(@PathVariable UUID organizationId) {
		return documents.list(organizationId);
	}

	@GetMapping("/documents/{documentId}")
	@Operation(summary = "Read a document",
			description = "Same rules as the list: a draft only with knowledge:manage, an internal document only "
					+ "with knowledge:read_internal. An article includes its text.")
	@ApiResponse(responseCode = "200", description = "The document.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read knowledge.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such document in this organization, one the account may not read, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	DocumentDetails read(@PathVariable UUID organizationId, @PathVariable UUID documentId) {
		return documents.read(organizationId, documentId);
	}

	@PutMapping("/documents/{documentId}")
	@Operation(summary = "Change a document",
			description = "Requires knowledge:manage. Sets the title, the text (articles only; a PDF has none), the "
					+ "visibility and the publication. A new title or text sends the document back to be indexed; "
					+ "visibility and publication do not. Sending the current values changes nothing.")
	@ApiResponse(responseCode = "200", description = "The document.")
	@ApiResponse(responseCode = "400",
			description = "A title or text out of range, a text for a PDF, or an unknown or missing visibility or "
					+ "publication.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks knowledge:manage.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such document in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	DocumentDetails update(@PathVariable UUID organizationId, @PathVariable UUID documentId,
			@Valid @RequestBody DocumentRequest request) {
		return documents.update(organizationId, documentId, request.title(), request.body(), request.visibility(),
				request.publicationStatus());
	}

	@PutMapping(path = "/documents/{documentId}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@Operation(summary = "Replace the file of a PDF document",
			description = "Requires knowledge:manage. Same rules as an upload. The document keeps its id, title, "
					+ "visibility and publication, and goes back to be indexed; the previous file is deleted.")
	@ApiResponse(responseCode = "200", description = "The document with its new file.")
	@ApiResponse(responseCode = "400", description = "No file, an empty file or not a PDF.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks knowledge:manage.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such document in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The document is an article.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "413", description = "A file larger than 20 MB.",
			content = @Content(mediaType = "application/problem+json"))
	DocumentDetails replaceFile(@PathVariable UUID organizationId, @PathVariable UUID documentId,
			@RequestPart("file") MultipartFile file) {
		return documents.replaceFile(organizationId, documentId, file);
	}

	@GetMapping("/documents/{documentId}/file")
	@Operation(summary = "Download the file of a PDF document",
			description = "Same rules as reading the document. Always sent as a download.")
	@ApiResponse(responseCode = "200", description = "The file.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization cannot read knowledge.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "No such document in this organization, one the account may not read, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The document is an article.",
			content = @Content(mediaType = "application/problem+json"))
	ResponseEntity<InputStreamResource> download(@PathVariable UUID organizationId, @PathVariable UUID documentId) {
		var file = documents.download(organizationId, documentId);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.contentLength(file.sizeBytes())
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(file.filename(), StandardCharsets.UTF_8).build().toString())
			.header("X-Content-Type-Options", "nosniff")
			.header(HttpHeaders.CACHE_CONTROL, "private, no-store")
			.body(new InputStreamResource(file.content()));
	}

	@PostMapping("/documents/{documentId}/indexing")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Operation(summary = "Index a document again",
			description = "Requires knowledge:manage. The document goes back to PENDING and is indexed again in the "
					+ "background, for example after a failure; a run in progress discards its result.")
	@ApiResponse(responseCode = "202", description = "The document, waiting to be indexed.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks knowledge:manage.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such document in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	DocumentDetails reindex(@PathVariable UUID organizationId, @PathVariable UUID documentId) {
		return documents.reindex(organizationId, documentId);
	}

	@DeleteMapping("/documents/{documentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete a document",
			description = "Requires knowledge:manage. Deletes it for good, with its chunks and its file.")
	@ApiResponse(responseCode = "204", description = "Deleted.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks knowledge:manage.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "No such document in this organization, or not a member.",
			content = @Content(mediaType = "application/problem+json"))
	void delete(@PathVariable UUID organizationId, @PathVariable UUID documentId) {
		documents.delete(organizationId, documentId);
	}

	/** Lengths are checked by the service after trimming; visibility is optional (INTERNAL). */
	record ArticleRequest(String title, String body, DocumentVisibility visibility) {
	}

	/** Every field is sent, as with a PUT; body only for an article. */
	record DocumentRequest(String title, String body, @NotNull DocumentVisibility visibility,
			@NotNull PublicationStatus publicationStatus) {
	}
}
