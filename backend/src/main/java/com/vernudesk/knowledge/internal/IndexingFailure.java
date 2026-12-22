package com.vernudesk.knowledge.internal;

/**
 * A permanent failure of a document's content: indexing it again would fail the same way, so it
 * is not retried (ADR-0010). The reason is a fixed sentence shown to the people who manage the
 * library; it never contains the document's content or internal details.
 */
class IndexingFailure extends RuntimeException {

	private IndexingFailure(String reason) {
		super(reason, null, false, false);
	}

	String reason() {
		return getMessage();
	}

	static IndexingFailure unreadable() {
		return new IndexingFailure("The file is not a readable PDF.");
	}

	static IndexingFailure encrypted() {
		return new IndexingFailure("The PDF is encrypted.");
	}

	static IndexingFailure tooManyPages(int maxPages) {
		return new IndexingFailure("The PDF has more than %d pages.".formatted(maxPages));
	}

	static IndexingFailure tooMuchText(int maxCharacters) {
		return new IndexingFailure("The PDF has more than %d characters of text.".formatted(maxCharacters));
	}

	static IndexingFailure tooSlow(long seconds) {
		return new IndexingFailure("Reading the PDF took longer than %d seconds.".formatted(seconds));
	}

	static IndexingFailure noText() {
		return new IndexingFailure("The PDF has no text layer.");
	}

	static IndexingFailure rejectedByEmbeddingProvider() {
		return new IndexingFailure("The embedding provider rejected the text of the document.");
	}

	static IndexingFailure exhausted(int attempts) {
		return new IndexingFailure("Indexing failed after %d attempts.".formatted(attempts));
	}
}
