package com.vernudesk.knowledge.internal;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The life cycle of a knowledge document (VD-S3-01), without a database. */
class KnowledgeDocumentTests {

	private static final UUID ORGANIZATION = UUID.fromString("01a25d08-b68e-7c42-b1c9-7b919407a02e");
	private static final UUID ADMIN = UUID.fromString("01a25d08-b68e-7c42-b1c9-7b919407a02f");

	@Test
	void aNewDocumentIsAnInternalDraftWaitingToBeIndexed() {
		var article = article();

		assertEquals(DocumentType.ARTICLE, article.getType());
		assertEquals(DocumentVisibility.INTERNAL, article.getVisibility());
		assertEquals(PublicationStatus.DRAFT, article.getPublicationStatus());
		assertEquals(IndexingStatus.PENDING, article.getIndexingStatus());
		assertNull(article.getStorageKey());
		assertFalse(article.isReadableByCustomers());
	}

	@Test
	void aPdfKeepsItsFileAndHasNoTextOfItsOwn() {
		var file = pdfFile();
		var pdf = KnowledgeDocument.pdf(ORGANIZATION, ADMIN, "Billing guide", file, DocumentVisibility.SHARED_WITH_CUSTOMERS);

		assertEquals(DocumentType.PDF, pdf.getType());
		assertNull(pdf.getBody());
		assertEquals(file.storageKey(), pdf.getStorageKey());
		assertEquals("billing.pdf", pdf.getOriginalFilename());
		assertEquals("application/pdf", pdf.getContentType());
		assertEquals(2048L, pdf.getSizeBytes());
		assertArrayEquals(file.sha256(), pdf.getSha256());
		assertThrows(IllegalDocumentChangeException.class, () -> pdf.editArticle("Title", "Text"));
		assertThrows(IllegalDocumentChangeException.class, () -> article().replaceFile(pdfFile()));
	}

	@Test
	void onlyAPublishedSharedDocumentReachesCustomers() {
		var article = article();

		article.changeVisibility(DocumentVisibility.SHARED_WITH_CUSTOMERS);
		assertFalse(article.isReadableByCustomers(), "a shared draft is not readable yet");
		article.publish();
		assertTrue(article.isReadableByCustomers());
		article.changeVisibility(DocumentVisibility.INTERNAL);
		assertFalse(article.isReadableByCustomers());
		article.changeVisibility(DocumentVisibility.SHARED_WITH_CUSTOMERS);
		article.unpublish();
		assertFalse(article.isReadableByCustomers());
	}

	@Test
	void indexingGoesFromPendingThroughProcessingToIndexedOrFailed() {
		var indexed = article();
		indexed.startIndexing();
		assertEquals(IndexingStatus.PROCESSING, indexed.getIndexingStatus());
		var when = Instant.parse("2026-12-22T10:00:00Z");
		indexed.finishIndexing(when);
		assertEquals(IndexingStatus.INDEXED, indexed.getIndexingStatus());
		assertEquals(when, indexed.getIndexedAt());
		assertNull(indexed.getIndexingError());

		var failed = article();
		failed.startIndexing();
		failed.failIndexing("  The PDF has no text layer.  ");
		assertEquals(IndexingStatus.FAILED, failed.getIndexingStatus());
		assertEquals("The PDF has no text layer.", failed.getIndexingError());
		assertNull(failed.getIndexedAt());

		failed.requestIndexing();
		assertEquals(IndexingStatus.PENDING, failed.getIndexingStatus());
		assertNull(failed.getIndexingError(), "a retry starts clean");
	}

	@Test
	void indexingStepsOutOfOrderAreRefused() {
		var document = article();

		assertThrows(IllegalDocumentChangeException.class, () -> document.finishIndexing(Instant.now()));
		assertThrows(IllegalDocumentChangeException.class, () -> document.failIndexing("Too late"));
		assertThrows(IllegalDocumentChangeException.class, () -> document.chunk(0, "Text", null));
		document.startIndexing();
		document.startIndexing(); // a run that stopped without a result starts again
		document.finishIndexing(Instant.now());
		assertThrows(IllegalDocumentChangeException.class, document::startIndexing, "nothing changed since");
	}

	@Test
	void changingTheContentDiscardsTheChunksOfARunInProgress() {
		var article = article();
		article.startIndexing();

		article.editArticle("Reset your password", "Open Settings, then Security.");

		assertEquals(IndexingStatus.PENDING, article.getIndexingStatus());
		assertThrows(IllegalDocumentChangeException.class, () -> article.finishIndexing(Instant.now()),
				"the old run cannot mark the new content as indexed");

		var pdf = KnowledgeDocument.pdf(ORGANIZATION, ADMIN, "Guide", pdfFile(), DocumentVisibility.INTERNAL);
		pdf.startIndexing();
		pdf.finishIndexing(Instant.now());
		pdf.replaceFile(pdfFile());
		assertEquals(IndexingStatus.PENDING, pdf.getIndexingStatus());
		assertNull(pdf.getIndexedAt());
		pdf.startIndexing();
		pdf.finishIndexing(Instant.now());
		pdf.retitle("Billing guide 2027");
		assertEquals(IndexingStatus.PENDING, pdf.getIndexingStatus());
	}

	@Test
	void eachChangeOfContentIsANewGenerationThatOldRunsCannotFinish() {
		var article = article();
		assertEquals(0, article.getIndexingGeneration());
		article.startIndexing();
		assertTrue(article.isIndexing(0));

		article.editArticle("New title", "New text.");
		article.startIndexing(); // a newer run starts before the old one ends

		assertEquals(1, article.getIndexingGeneration());
		assertFalse(article.isIndexing(0), "the old run must discard its result");
		assertTrue(article.isIndexing(1));
		article.changeVisibility(DocumentVisibility.SHARED_WITH_CUSTOMERS);
		article.publish();
		assertEquals(1, article.getIndexingGeneration(), "visibility and publication are not content");
	}

	@Test
	void visibilityAndPublicationNeverRequireReindexing() {
		var article = article();
		article.startIndexing();
		article.finishIndexing(Instant.now());

		article.changeVisibility(DocumentVisibility.SHARED_WITH_CUSTOMERS);
		article.publish();
		article.unpublish();

		assertEquals(IndexingStatus.INDEXED, article.getIndexingStatus());
	}

	@Test
	void aFailureReasonIsRequiredAndKeptToTheColumnSize() {
		var document = article();
		document.startIndexing();

		assertThrows(IllegalArgumentException.class, () -> document.failIndexing("   "));
		document.failIndexing("x".repeat(600));

		assertEquals(KnowledgeDocument.MAX_INDEXING_ERROR, document.getIndexingError().length());
	}

	@Test
	void aStoredPdfIsChecked() {
		var key = ORGANIZATION + "/01a29921-8b0d-71a9-8091-a04d9422a0ae";
		assertThrows(IllegalArgumentException.class, () -> new StoredPdf(key, "a.pdf", 0, new byte[32]));
		assertThrows(IllegalArgumentException.class, () -> new StoredPdf(key, "a.pdf", 10, new byte[31]));
		assertThrows(NullPointerException.class, () -> new StoredPdf(null, "a.pdf", 10, new byte[32]));
	}

	private static KnowledgeDocument article() {
		return KnowledgeDocument.article(ORGANIZATION, ADMIN, "Reset a password", "Use the link on the sign-in page.",
				DocumentVisibility.INTERNAL);
	}

	private static StoredPdf pdfFile() {
		var hash = new byte[32];
		hash[0] = 7;
		return new StoredPdf(ORGANIZATION + "/" + "01a29921-8b0d-71a9-8091-a04d9422a0ae", "billing.pdf", 2048, hash);
	}
}
