package com.vernudesk.knowledge.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Splits a document's text into chunks for retrieval (ADR-0010): about 1,200 characters each, with
 * 200 characters of overlap, cut at a paragraph break or a space when there is one near the end.
 * A chunk never spans two pages of a PDF, so its page number is exact.
 */
final class TextChunker {

	static final int TARGET_LENGTH = 1_200;
	static final int OVERLAP = 200;

	/** How far back from the target length a break is looked for. */
	private static final int SEARCH_WINDOW = 300;

	private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]");
	private static final Pattern SPACES = Pattern.compile("[ \\t\\u00A0]+");
	private static final Pattern SPACES_AROUND_NEWLINE = Pattern.compile(" ?\\n ?");
	private static final Pattern BLANK_LINES = Pattern.compile("\\n{3,}");

	private TextChunker() {
	}

	/** Text of one page of a PDF, or the whole text of an article ({@code page} is null). */
	record Section(Integer page, String text) {
	}

	record ChunkDraft(int index, String content, Integer page) {
	}

	/**
	 * Untrusted text made plain: line breaks unified, control characters removed, runs of spaces
	 * and blank lines collapsed. Nothing in it is interpreted.
	 */
	static String normalize(String text) {
		var unified = text.replace("\r\n", "\n").replace('\r', '\n');
		var plain = CONTROL.matcher(unified).replaceAll("");
		var spaced = SPACES.matcher(plain).replaceAll(" ");
		var lines = SPACES_AROUND_NEWLINE.matcher(spaced).replaceAll("\n");
		return BLANK_LINES.matcher(lines).replaceAll("\n\n").strip();
	}

	static List<ChunkDraft> chunk(List<Section> sections) {
		var chunks = new ArrayList<ChunkDraft>();
		for (var section : sections) {
			var text = section.text();
			var start = 0;
			while (start < text.length()) {
				var cut = cutPoint(text, start);
				var content = text.substring(start, cut).strip();
				if (!content.isEmpty()) {
					chunks.add(new ChunkDraft(chunks.size(), content, section.page()));
				}
				if (cut >= text.length()) {
					break;
				}
				start = nextStart(text, start, cut);
			}
		}
		return chunks;
	}

	private static int cutPoint(String text, int start) {
		var end = Math.min(start + TARGET_LENGTH, text.length());
		if (end == text.length()) {
			return end;
		}
		var earliest = end - SEARCH_WINDOW;
		var paragraph = text.lastIndexOf("\n\n", end);
		if (paragraph > earliest) {
			return paragraph;
		}
		for (var i = end; i > earliest; i--) {
			if (Character.isWhitespace(text.charAt(i))) {
				return i;
			}
		}
		return end;
	}

	/** The overlap starts at the beginning of a word, and always after the previous start. */
	private static int nextStart(String text, int start, int cut) {
		var next = Math.max(cut - OVERLAP, start + 1);
		while (next < cut && !Character.isWhitespace(text.charAt(next - 1))) {
			next++;
		}
		return next;
	}
}
