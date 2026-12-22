package com.vernudesk.storage;

import java.util.Locale;
import java.util.Optional;

/**
 * Display names of uploaded files (ADR-0009). A name is only shown and offered as the download
 * name; it never becomes part of a storage key or a path.
 */
public final class FileNames {

	private static final int MAX_LENGTH = 255;

	private FileNames() {
	}

	/**
	 * The last path segment, without control or invisible formatting characters (for example a
	 * right-to-left override that disguises the extension), at most 255 characters with the
	 * extension kept; empty if nothing usable is left.
	 */
	public static Optional<String> sanitize(String original) {
		if (original == null) {
			return Optional.empty();
		}
		var name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1)
			.replaceAll("[\\p{Cntrl}\\p{Cf}]", "")
			.strip();
		if (name.isEmpty() || name.equals(".") || name.equals("..")) {
			return Optional.empty();
		}
		if (name.length() > MAX_LENGTH) {
			var extension = extensionOf(name);
			var suffix = extension.isEmpty() || extension.length() > 10 ? "" : "." + extension;
			name = name.substring(0, MAX_LENGTH - suffix.length()) + suffix;
		}
		return Optional.of(name);
	}

	/** The extension in lower case, without the dot; empty if there is none. */
	public static String extensionOf(String filename) {
		var dot = filename.lastIndexOf('.');
		return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
	}
}
