package com.vernudesk.knowledge.internal;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.vernudesk.knowledge.internal.TextChunker.Section;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Normalizing and chunking text (ADR-0010). */
class TextChunkerTests {

	@Test
	void untrustedTextIsMadePlain() {
		var text = "  Title\r\n\r\n\r\n\r\nFirst\u0000 line\u0007 with   spaces\u00A0and\ttabs \n second line \u001b[31m";

		assertEquals("Title\n\nFirst line with spaces and tabs\nsecond line [31m", TextChunker.normalize(text));
	}

	@Test
	void aShortTextIsOneChunk() {
		var chunks = TextChunker.chunk(List.of(new Section(null, "Use the link on the sign-in page.")));

		assertEquals(1, chunks.size());
		assertEquals(0, chunks.get(0).index());
		assertEquals("Use the link on the sign-in page.", chunks.get(0).content());
		assertEquals(null, chunks.get(0).page());
	}

	@Test
	void aLongTextIsCutAtWordsWithOverlap() {
		var words = new StringBuilder();
		for (var i = 0; i < 1_000; i++) {
			words.append("w").append(i).append(' ');
		}
		var text = words.toString().strip();

		var chunks = TextChunker.chunk(List.of(new Section(null, text)));

		assertTrue(chunks.size() >= 5, "about 1,000 new characters per chunk");
		for (var i = 0; i < chunks.size(); i++) {
			var content = chunks.get(i).content();
			assertEquals(i, chunks.get(i).index());
			assertTrue(content.length() <= TextChunker.TARGET_LENGTH, content.length() + " characters");
			assertTrue(content.matches("w\\d+( w\\d+)*"), "cut between words: " + content);
		}
		for (var i = 1; i < chunks.size(); i++) {
			var previous = chunks.get(i - 1).content();
			var firstWord = chunks.get(i).content().split(" ")[0];
			var overlap = previous.substring(previous.lastIndexOf(" " + firstWord + " ") + 1);
			assertTrue(previous.contains(" " + firstWord + " "), "chunk " + i + " starts inside the previous one");
			assertTrue(overlap.length() <= TextChunker.OVERLAP && overlap.length() > TextChunker.OVERLAP - 20,
					"about 200 characters of overlap, got " + overlap.length());
			assertTrue(chunks.get(i).content().startsWith(overlap));
		}
		assertTrue(chunks.getLast().content().endsWith("w999"));
	}

	@Test
	void aParagraphBreakNearTheEndIsPreferred() {
		var text = "a".repeat(1_000) + "\n\n" + "b ".repeat(400);

		var chunks = TextChunker.chunk(List.of(new Section(null, text)));

		assertEquals("a".repeat(1_000), chunks.get(0).content());
	}

	@Test
	void aChunkNeverSpansTwoPages() {
		var chunks = TextChunker.chunk(List.of(new Section(1, "Page one."), new Section(2, "Page two.")));

		assertEquals(2, chunks.size());
		assertEquals(1, chunks.get(0).page());
		assertEquals("Page two.", chunks.get(1).content());
		assertEquals(2, chunks.get(1).page());
		assertEquals(1, chunks.get(1).index(), "indexes run across the whole document");
	}

	@Test
	void textWithoutSpacesStillMovesForward() {
		var chunks = TextChunker.chunk(List.of(new Section(null, "x".repeat(3_000))));

		assertEquals(3, chunks.size());
		assertEquals(TextChunker.TARGET_LENGTH, chunks.get(0).content().length());
	}
}
