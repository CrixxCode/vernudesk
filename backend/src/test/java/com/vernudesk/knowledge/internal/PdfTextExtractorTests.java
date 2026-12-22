package com.vernudesk.knowledge.internal;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Extracting text from hostile PDF files (ADR-0010): every problem is a fixed failure. */
class PdfTextExtractorTests {

	private final PdfTextExtractor extractor = new PdfTextExtractor();

	@Test
	void extractsTheTextOfEachPageThatHasSome() {
		var sections = extractor.extract(TestPdfs.withPages("Reset your password", "", "Billing\nInvoices"));

		assertEquals(2, sections.size());
		assertEquals(1, sections.get(0).page());
		assertEquals("Reset your password", sections.get(0).text());
		assertEquals(3, sections.get(1).page());
		assertEquals("Billing\nInvoices", sections.get(1).text());
	}

	@Test
	void aFileThatIsNotAReadablePdfFails() {
		expectFailure("The file is not a readable PDF.",
				() -> extractor.extract("%PDF-1.7\nthis is not a PDF".getBytes(StandardCharsets.US_ASCII)));
		expectFailure("The file is not a readable PDF.", () -> extractor.extract(new byte[0]));
	}

	@Test
	void encryptedPdfsAreRefusedEvenWithoutAUserPassword() {
		expectFailure("The PDF is encrypted.", () -> extractor.extract(TestPdfs.encrypted("Secret")));
		expectFailure("The PDF is encrypted.", () -> extractor.extract(TestPdfs.encryptedWithoutUserPassword("Secret")));
	}

	@Test
	void aPdfWithoutTextFails() {
		expectFailure("The PDF has no text layer.", () -> extractor.extract(TestPdfs.blankPages(2)));
	}

	@Test
	void limitsArePermanentFailures() {
		expectFailure("The PDF has more than 300 pages.", () -> extractor.extract(TestPdfs.blankPages(301)));
		var small = new PdfTextExtractor(300, 10, Duration.ofSeconds(60));
		expectFailure("The PDF has more than 10 characters of text.",
				() -> small.extract(TestPdfs.withPages("More than ten characters")));
		var hasty = new PdfTextExtractor(300, 1_000_000, Duration.ZERO);
		expectFailure("Reading the PDF took longer than 0 seconds.", () -> hasty.extract(TestPdfs.withPages("Text")));
	}

	private static void expectFailure(String reason, Supplier<?> extraction) {
		var failure = assertThrows(IndexingFailure.class, extraction::get);
		assertEquals(reason, failure.reason());
	}
}
