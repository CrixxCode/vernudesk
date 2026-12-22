package com.vernudesk.knowledge.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The checks of an uploaded PDF (VD-S3-02), before it is stored. */
class PdfUploadTests {

	private static final byte[] PDF = "%PDF-1.7\n1 0 obj\n".getBytes(StandardCharsets.US_ASCII);

	@Test
	void aPdfWithAPdfNameIsAcceptedWithItsHash() throws Exception {
		var upload = PdfUpload.of("C:\\Users\\me\\Manual.PDF", PDF);

		assertEquals("Manual.PDF", upload.filename());
		assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(PDF), upload.sha256());
		var stored = upload.storedAs("01a25d08-b68e-7c42-b1c9-7b919407a02e/01a29921-8b0d-71a9-8091-a04d9422a0ae");
		assertEquals(PDF.length, stored.sizeBytes());
		assertEquals("Manual.PDF", stored.originalFilename());
	}

	@Test
	void theContentDecidesNotTheNameOrTheBrowser() {
		expectStatus(HttpStatus.BAD_REQUEST, "guide.pdf", "<html><script>".getBytes(StandardCharsets.UTF_8));
		expectStatus(HttpStatus.BAD_REQUEST, "guide.pdf", "%PDF".getBytes(StandardCharsets.US_ASCII));
		expectStatus(HttpStatus.BAD_REQUEST, "guide.pdf", new byte[0]);
		expectStatus(HttpStatus.BAD_REQUEST, "guide.exe", PDF);
		expectStatus(HttpStatus.BAD_REQUEST, "guide", PDF);
		expectStatus(HttpStatus.BAD_REQUEST, "guide\u202Efdp.exe", PDF);
		expectStatus(HttpStatus.BAD_REQUEST, null, PDF);
	}

	@Test
	void aFileOverTwentyMegabytesIsTooLarge() {
		var content = new byte[(int) PdfUpload.MAX_SIZE_BYTES + 1];
		System.arraycopy(PDF, 0, content, 0, PDF.length);

		expectStatus(HttpStatus.PAYLOAD_TOO_LARGE, "large.pdf", content);
	}

	@Test
	void theTitleComesFromTheNameWithoutItsExtension() {
		assertEquals("Billing guide", KnowledgeDocuments.titleFrom("Billing guide.pdf"));
		assertEquals("Manual", KnowledgeDocuments.titleFrom("Manual.PDF"));
		assertEquals(".pdf", KnowledgeDocuments.titleFrom(".pdf"));
		assertEquals(200, KnowledgeDocuments.titleFrom("x".repeat(250) + ".pdf").length());
	}

	private static void expectStatus(HttpStatus status, String filename, byte[] content) {
		var error = assertThrows(ErrorResponseException.class, () -> PdfUpload.of(filename, content));
		assertEquals(status.value(), error.getStatusCode().value());
	}
}
