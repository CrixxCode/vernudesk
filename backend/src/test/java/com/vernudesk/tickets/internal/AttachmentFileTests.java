package com.vernudesk.tickets.internal;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

import com.vernudesk.tickets.internal.AttachmentFile.Type;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Validation of uploaded files (ADR-0009, VD-043), without a database. */
class AttachmentFileTests {

	static final byte[] PDF = "%PDF-1.7\n1 0 obj\n".getBytes(StandardCharsets.US_ASCII);
	static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13 };
	static final byte[] JPEG = { (byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 0, 16 };
	static final byte[] WEBP = { 'R', 'I', 'F', 'F', 4, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' ' };

	@Test
	void detectsTheAllowedTypesFromTheirContent() {
		assertEquals(Type.PDF, AttachmentFile.of("report.pdf", PDF).type());
		assertEquals(Type.PNG, AttachmentFile.of("screen.PNG", PNG).type());
		assertEquals(Type.JPEG, AttachmentFile.of("photo.jpg", JPEG).type());
		assertEquals(Type.JPEG, AttachmentFile.of("photo.jpeg", JPEG).type());
		assertEquals(Type.WEBP, AttachmentFile.of("image.webp", WEBP).type());
		assertEquals(Type.TEXT, AttachmentFile.of("notes.txt", utf8("Línea 1\nLínea 2 ✓")).type());
		assertEquals(Type.TEXT, AttachmentFile.of("server.log", utf8("2026-12-21 ERROR boom")).type());
		assertEquals(Type.TEXT, AttachmentFile.of("data.csv", utf8("a,b\n1,2")).type());
		assertEquals("text/plain", AttachmentFile.of("notes.txt", utf8("hi")).type().contentType());
	}

	@Test
	void theExtensionMustMatchTheContent() {
		expectInvalid("report.pdf", utf8("<html><script>alert(1)</script></html>"));
		expectInvalid("screen.png", PDF);
		expectInvalid("report.txt", PDF);
		expectInvalid("report", PDF);
		expectInvalid("page.html", utf8("just text"));
	}

	@Test
	void markupAndBinaryContentAreNotPlainText() {
		expectInvalid("page.txt", utf8("<!DOCTYPE html><p>hi</p>"));
		expectInvalid("logo.txt", utf8("  \n<svg xmlns=\"http://www.w3.org/2000/svg\"/>"));
		expectInvalid("bom.txt", utf8("\uFEFF <html></html>"));
		expectInvalid("logo.svg", utf8("<svg/>"));
		expectInvalid("nul.txt", new byte[] { 'a', 0, 'b' });
		expectInvalid("latin1.txt", new byte[] { 'c', 'a', 'f', (byte) 0xe9 });
		expectInvalid("program.txt", new byte[] { 'M', 'Z', (byte) 0x90, 0, 3 });
	}

	@Test
	void emptyFilesAreRefusedAndLargeOnesAreTooLarge() {
		expectInvalid("empty.txt", new byte[0]);

		var tooLarge = Arrays.copyOf(PDF, (int) AttachmentFile.MAX_SIZE_BYTES + 1);
		var problem = assertThrows(ErrorResponseException.class, () -> AttachmentFile.of("big.pdf", tooLarge));
		assertEquals(HttpStatus.PAYLOAD_TOO_LARGE.value(), problem.getStatusCode().value());
		var exactlyTheLimit = Arrays.copyOf(PDF, (int) AttachmentFile.MAX_SIZE_BYTES);
		assertEquals(Type.PDF, AttachmentFile.of("limit.pdf", exactlyTheLimit).type());
	}

	@Test
	void filenamesAreSanitized() {
		assertEquals(Optional.of("passwd.txt"), AttachmentFile.sanitizeFilename("../../etc/passwd.txt"));
		assertEquals(Optional.of("boot.ini.txt"), AttachmentFile.sanitizeFilename("C:\\Windows\\boot.ini.txt"));
		assertEquals(Optional.of("invoicefdp.exe"), AttachmentFile.sanitizeFilename("invoice\u202Efdp.exe"));
		assertEquals(Optional.of("a b.txt"), AttachmentFile.sanitizeFilename("  a\u0000\n b.txt "));
		assertEquals(Optional.empty(), AttachmentFile.sanitizeFilename(".."));
		assertEquals(Optional.empty(), AttachmentFile.sanitizeFilename("folder/"));
		assertEquals(Optional.empty(), AttachmentFile.sanitizeFilename(null));

		var longName = AttachmentFile.sanitizeFilename("x".repeat(300) + ".pdf").orElseThrow();
		assertEquals(255, longName.length());
		assertEquals(".pdf", longName.substring(251));
		assertEquals("report.pdf", AttachmentFile.of("dir/report.pdf", PDF).filename());
		expectInvalid("/", PDF);
	}

	@Test
	void computesTheSha256OfTheContent() {
		assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
				HexFormat.of().formatHex(AttachmentFile.of("abc.txt", utf8("abc")).sha256()));
	}

	private static void expectInvalid(String filename, byte[] content) {
		var problem = assertThrows(ErrorResponseException.class, () -> AttachmentFile.of(filename, content),
				filename);
		assertEquals(HttpStatus.BAD_REQUEST.value(), problem.getStatusCode().value(), filename);
	}

	private static byte[] utf8(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}
}
