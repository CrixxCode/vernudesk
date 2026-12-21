package com.vernudesk.tickets.internal;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * An uploaded file that passed validation (ADR-0009, VD-043): allowed type detected from its
 * content, extension matching that type, size within the limit and a safe display name.
 *
 * @param filename the sanitized original name, only for display and the download name
 */
record AttachmentFile(String filename, Type type, byte[] content, byte[] sha256) {

	/** 10 MB per file (VD-043). */
	static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;

	private static final int MAX_FILENAME_LENGTH = 255;

	/** The allowed types, detected by content; the extension must be one of the type's. */
	enum Type {

		PDF("application/pdf", Set.of("pdf")),
		PNG("image/png", Set.of("png")),
		JPEG("image/jpeg", Set.of("jpg", "jpeg")),
		WEBP("image/webp", Set.of("webp")),
		TEXT("text/plain", Set.of("txt", "log", "csv"));

		private final String contentType;
		private final Set<String> extensions;

		Type(String contentType, Set<String> extensions) {
			this.contentType = contentType;
			this.extensions = extensions;
		}

		String contentType() {
			return contentType;
		}
	}

	/**
	 * Validates one uploaded file.
	 *
	 * @throws org.springframework.web.ErrorResponseException {@code 413} if it is too large,
	 *         {@code 400} if it is empty, has no usable name or is not an allowed type
	 */
	static AttachmentFile of(String originalFilename, byte[] content) {
		if (content.length > MAX_SIZE_BYTES) {
			throw TicketProblems.fileTooLarge();
		}
		if (content.length == 0) {
			throw TicketProblems.invalidFile();
		}
		var filename = sanitizeFilename(originalFilename).orElseThrow(TicketProblems::invalidFile);
		var type = detect(content).filter(detected -> detected.extensions.contains(extensionOf(filename)))
			.orElseThrow(TicketProblems::invalidFile);
		return new AttachmentFile(filename, type, content, sha256(content));
	}

	/** The type given by the content's signature, never by the name or the browser's header. */
	static Optional<Type> detect(byte[] content) {
		if (startsWith(content, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
			return Optional.of(Type.PDF);
		}
		if (startsWith(content, new byte[] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n' })) {
			return Optional.of(Type.PNG);
		}
		if (startsWith(content, new byte[] { (byte) 0xff, (byte) 0xd8, (byte) 0xff })) {
			return Optional.of(Type.JPEG);
		}
		if (content.length >= 12 && startsWith(content, "RIFF".getBytes(StandardCharsets.US_ASCII))
				&& Arrays.equals(content, 8, 12, "WEBP".getBytes(StandardCharsets.US_ASCII), 0, 4)) {
			return Optional.of(Type.WEBP);
		}
		return isPlainText(content) ? Optional.of(Type.TEXT) : Optional.empty();
	}

	/**
	 * Strict UTF-8 without NUL bytes, and not markup: text whose first visible character is
	 * {@code <} (HTML, SVG, XML) is refused even with a {@code .txt} name (ADR-0009).
	 */
	private static boolean isPlainText(byte[] content) {
		String text;
		try {
			text = StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(ByteBuffer.wrap(content))
				.toString();
		}
		catch (CharacterCodingException ex) {
			return false;
		}
		if (text.indexOf('\0') >= 0) {
			return false;
		}
		var visible = text.strip();
		if (visible.startsWith("\uFEFF")) {
			visible = visible.substring(1).strip();
		}
		return !visible.startsWith("<");
	}

	/**
	 * The last path segment, without control or invisible formatting characters (for example a
	 * right-to-left override that disguises the extension), at most 255 characters with the
	 * extension kept.
	 */
	static Optional<String> sanitizeFilename(String original) {
		if (original == null) {
			return Optional.empty();
		}
		var name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1)
			.replaceAll("[\\p{Cntrl}\\p{Cf}]", "")
			.strip();
		if (name.isEmpty() || name.equals(".") || name.equals("..")) {
			return Optional.empty();
		}
		if (name.length() > MAX_FILENAME_LENGTH) {
			var extension = extensionOf(name);
			var suffix = extension.isEmpty() || extension.length() > 10 ? "" : "." + extension;
			name = name.substring(0, MAX_FILENAME_LENGTH - suffix.length()) + suffix;
		}
		return Optional.of(name);
	}

	private static String extensionOf(String filename) {
		var dot = filename.lastIndexOf('.');
		return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
	}

	private static boolean startsWith(byte[] content, byte[] prefix) {
		return content.length >= prefix.length && Arrays.equals(content, 0, prefix.length, prefix, 0, prefix.length);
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
