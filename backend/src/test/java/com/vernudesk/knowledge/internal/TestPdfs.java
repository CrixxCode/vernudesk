package com.vernudesk.knowledge.internal;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Real PDF files for the tests, written with PDFBox. */
final class TestPdfs {

	private TestPdfs() {
	}

	/** One page per text; a blank text makes a page without text. */
	static byte[] withPages(String... pages) {
		try (var pdf = new PDDocument()) {
			for (var text : pages) {
				addPage(pdf, text);
			}
			return bytesOf(pdf);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	static byte[] blankPages(int count) {
		return withPages(blanks(count));
	}

	/** Protected with a user password, so it cannot be opened without it. */
	static byte[] encrypted(String text) {
		return protect(text, "user-secret");
	}

	/** Protected with an owner password only: it opens, but it is still encrypted. */
	static byte[] encryptedWithoutUserPassword(String text) {
		return protect(text, "");
	}

	private static byte[] protect(String text, String userPassword) {
		try (var pdf = new PDDocument()) {
			addPage(pdf, text);
			var policy = new StandardProtectionPolicy("owner-secret", userPassword, new AccessPermission());
			policy.setEncryptionKeyLength(128);
			pdf.protect(policy);
			return bytesOf(pdf);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static String[] blanks(int count) {
		var pages = new String[count];
		Arrays.fill(pages, "");
		return pages;
	}

	private static void addPage(PDDocument pdf, String text) throws IOException {
		var page = new PDPage();
		pdf.addPage(page);
		if (text.isBlank()) {
			return;
		}
		try (var content = new PDPageContentStream(pdf, page)) {
			content.beginText();
			content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
			content.setLeading(14);
			content.newLineAtOffset(50, 750);
			for (var line : text.split("\n")) {
				content.showText(line);
				content.newLine();
			}
			content.endText();
		}
	}

	private static byte[] bytesOf(PDDocument pdf) throws IOException {
		var out = new ByteArrayOutputStream();
		pdf.save(out);
		return out.toByteArray();
	}
}
