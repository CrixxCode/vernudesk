package com.vernudesk.knowledge.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import com.vernudesk.storage.FileNames;

/**
 * An uploaded PDF that passed the checks of VD-S3-02: not empty, at most 20 MB, a {@code .pdf}
 * name and the PDF signature at the start of its content, never trusting the browser's type.
 * Whether the file can really be parsed, and how many pages it has, is checked when its text is
 * extracted (VD-S3-04), which treats the file as hostile.
 *
 * @param filename the sanitized original name, only for display and the download name
 */
record PdfUpload(String filename, byte[] content, byte[] sha256) {

	/** 20 MB per PDF, decided by the project owner on 2026-12-22. */
	static final long MAX_SIZE_BYTES = 20L * 1024 * 1024;

	private static final byte[] SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);

	/**
	 * @throws org.springframework.web.ErrorResponseException {@code 413} if it is too large,
	 *         {@code 400} if it is empty, has no usable {@code .pdf} name or is not a PDF
	 */
	static PdfUpload of(String originalFilename, byte[] content) {
		if (content.length > MAX_SIZE_BYTES) {
			throw KnowledgeProblems.pdfTooLarge();
		}
		var filename = FileNames.sanitize(originalFilename)
			.filter(name -> FileNames.extensionOf(name).equals("pdf"))
			.orElseThrow(KnowledgeProblems::invalidPdf);
		if (content.length < SIGNATURE.length || !Arrays.equals(content, 0, SIGNATURE.length, SIGNATURE, 0,
				SIGNATURE.length)) {
			throw KnowledgeProblems.invalidPdf();
		}
		return new PdfUpload(filename, content, sha256(content));
	}

	StoredPdf storedAs(String storageKey) {
		return new StoredPdf(storageKey, filename, content.length, sha256);
	}

	private static byte[] sha256(byte[] content) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(content);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is always available", ex);
		}
	}
}
