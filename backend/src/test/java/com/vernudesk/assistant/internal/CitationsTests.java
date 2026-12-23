package com.vernudesk.assistant.internal;

import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Citations can only point to excerpts the model was given (VD-S4-06): others are removed from the
 * text and counted, and the model's way of saying that the excerpts do not answer is recognized.
 */
class CitationsTests {

	@Test
	void citationsOfRealExcerptsAreKept() {
		var verified = Citations.verify("Open Settings [1]. Then choose Security [2][1].", 2);

		assertEquals("Open Settings [1]. Then choose Security [2][1].", verified.text());
		assertEquals(Set.of(1, 2), verified.cited());
		assertEquals(0, verified.removed());
	}

	@Test
	void citationsOfNumbersNoExcerptHasAreRemoved() {
		var verified = Citations.verify("Open Settings [1][4]. Then call us [9].\nOr write [3] [0].", 3);

		assertEquals("Open Settings [1]. Then call us.\nOr write [3].", verified.text());
		assertEquals(Set.of(1, 3), verified.cited());
		assertEquals(3, verified.removed());
	}

	@Test
	void listsAreReadAndWrittenOneNumberPerBracket() {
		var verified = Citations.verify("Reset it [1, 3, 1, 7].", 3);

		assertEquals("Reset it [1][3].", verified.text());
		assertEquals(Set.of(1, 3), verified.cited());
		assertEquals(1, verified.removed());
	}

	@Test
	void textWithoutCitationsCitesNothing() {
		var verified = Citations.verify("Reset it from Settings (step 1), see [the guide] or [x].", 3);

		assertEquals("Reset it from Settings (step 1), see [the guide] or [x].", verified.text());
		assertTrue(verified.cited().isEmpty());
		assertEquals(0, verified.removed());
	}

	@Test
	void theModelSayingThereIsNoEvidenceIsRecognized() {
		for (var answer : new String[] { "NO_EVIDENCE", "no_evidence.", "**NO_EVIDENCE**", "`NO_EVIDENCE`" }) {
			assertTrue(Citations.saysNoEvidence(answer), answer);
		}
		for (var answer : new String[] { "NO EVIDENCE", "Open Settings [1].",
				"NO_EVIDENCE for billing, but passwords are reset from Settings [1]." }) {
			assertFalse(Citations.saysNoEvidence(answer), answer);
		}
	}
}
