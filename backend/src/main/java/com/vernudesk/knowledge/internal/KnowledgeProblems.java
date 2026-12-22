package com.vernudesk.knowledge.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Problem responses of the knowledge API, with fixed details and no internal data. */
final class KnowledgeProblems {

	private KnowledgeProblems() {
	}

	/** No such document in the organization: the same answer whatever the reason. */
	static ErrorResponseException documentNotFound() {
		return of(HttpStatus.NOT_FOUND, "The document was not found.");
	}

	static ErrorResponseException invalidPdf() {
		return of(HttpStatus.BAD_REQUEST, "Send one PDF file, not empty, with a .pdf name.");
	}

	static ErrorResponseException pdfTooLarge() {
		return of(HttpStatus.PAYLOAD_TOO_LARGE, "A PDF can be at most 20 MB.");
	}

	static ErrorResponseException invalidTitle() {
		return of(HttpStatus.BAD_REQUEST, "The title must have between 1 and 200 characters.");
	}

	/** An article needs a text; a PDF has none, so sending one for it is a mistake. */
	static ErrorResponseException invalidBody(DocumentType type) {
		return type == DocumentType.ARTICLE
				? of(HttpStatus.BAD_REQUEST, "The text of an article must have between 1 and 100000 characters.")
				: of(HttpStatus.BAD_REQUEST, "A PDF document has no text: send only its title.");
	}

	/** Only a PDF document has a file, to replace or to download. */
	static ErrorResponseException notAPdf() {
		return of(HttpStatus.CONFLICT, "Only a PDF document has a file.");
	}

	private static ErrorResponseException of(HttpStatus status, String detail) {
		return new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, detail), null);
	}
}
