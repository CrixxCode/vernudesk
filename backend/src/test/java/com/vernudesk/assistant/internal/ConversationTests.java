package com.vernudesk.assistant.internal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSourceType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rules of the conversation (VD-S5-12, ADR-0014): how the history is checked and trimmed, how a
 * reply without sources is recognized, and how the two searches of a follow-up are merged; and of
 * the saved conversations (VD-S5-13, ADR-0015): the title and the stored references.
 */
class ConversationTests {

	@Test
	void noHistoryIsAnEmptyOne() {
		assertEquals(List.of(), ConversationHistory.of(null));
		assertEquals(List.of(), ConversationHistory.of(List.of()));
	}

	@Test
	void onlyTheNewestFourTurnsAreKeptWithoutCitations() {
		var turns = new ArrayList<ConversationHistory.Turn>();
		for (int i = 1; i <= 6; i++) {
			turns.add(new ConversationHistory.Turn("  Q" + i + "?\n", "Answer " + i + " [1][2], see [3, 4]."));
		}

		var kept = ConversationHistory.of(turns);

		assertEquals(List.of("Q3?", "Q4?", "Q5?", "Q6?"), kept.stream().map(ConversationHistory.Turn::question).toList());
		assertEquals("Answer 6, see.", kept.getLast().answer(), "citations are removed");
	}

	@Test
	void aFollowUpRefersToTheNewestTurnThatWasNotConversation() {
		var question = new ConversationHistory.Turn("Refunds?", null);
		var thanks = new ConversationHistory.Turn("Thanks!", "You're welcome.", true);
		var hello = new ConversationHistory.Turn("Hello!", "Hi.", true);

		assertEquals("Refunds?", ConversationHistory.topicQuestion(List.of(hello, question, thanks, thanks)).orElseThrow());
		assertEquals("Refunds?", ConversationHistory.topicQuestion(List.of(question)).orElseThrow());
		assertTrue(ConversationHistory.topicQuestion(List.of(hello, thanks)).isEmpty(), "no topic to follow");
		assertTrue(ConversationHistory.topicQuestion(List.of()).isEmpty());
		assertTrue(ConversationHistory.of(List.of(thanks)).getFirst().conversational(), "kept when trimmed");
	}

	@Test
	void theOldestTurnsAreDroppedUntilTheyFitTheCharacters() {
		var answer = "a".repeat(2_500);
		var kept = ConversationHistory.of(List.of(new ConversationHistory.Turn("Q1?", answer),
				new ConversationHistory.Turn("Q2?", answer), new ConversationHistory.Turn("Q3?", answer)));

		assertEquals(List.of("Q2?", "Q3?"), kept.stream().map(ConversationHistory.Turn::question).toList());
	}

	@Test
	void aLongAnswerIsCutSoThatOneTurnAlwaysFits() {
		var kept = ConversationHistory.of(List.of(new ConversationHistory.Turn("Q?", "\uD83D\uDE00".repeat(9_000))));

		var answer = kept.getFirst().answer();
		assertEquals(ConversationHistory.MAX_ANSWER_LENGTH, answer.codePointCount(0, answer.length()));
		assertTrue(answer.endsWith("…"));
	}

	@Test
	void aTurnWithoutAnAnswerKeepsNone() {
		for (var none : Arrays.asList(null, "   ", "[1][2]")) {
			assertNull(ConversationHistory.of(List.of(new ConversationHistory.Turn("Q?", none))).getFirst().answer());
		}
	}

	@Test
	void aMalformedHistoryIsRefused() {
		var tooMany = new ArrayList<ConversationHistory.Turn>();
		for (int i = 0; i <= ConversationHistory.MAX_RECEIVED_TURNS; i++) {
			tooMany.add(new ConversationHistory.Turn("Q?", "A"));
		}
		assertThrows(InvalidQuestionException.class, () -> ConversationHistory.of(tooMany));
		assertThrows(InvalidQuestionException.class, () -> ConversationHistory.of(Arrays.asList((ConversationHistory.Turn) null)));
		for (var question : Arrays.asList(null, "", "   ", "a".repeat(1_001))) {
			assertThrows(InvalidQuestionException.class,
					() -> ConversationHistory.of(List.of(new ConversationHistory.Turn(question, "A"))));
		}
	}

	@Test
	void aReplyWithoutSourcesStartsWithTheMark() {
		assertEquals("Hi there!", ConversationReply.textOf("CHAT: Hi there!"));
		assertEquals("Hi there!", ConversationReply.textOf("  **CHAT:** Hi there!  "));
		assertEquals("Hi there!", ConversationReply.textOf("`CHAT`: Hi there!"));
		assertEquals("", ConversationReply.textOf("CHAT:"));
		assertNull(ConversationReply.textOf("Go to Settings [1]."));
		assertNull(ConversationReply.textOf("Say CHAT: hi"), "only at the start");
		assertNull(ConversationReply.textOf("chat: hi"), "the mark is exact");
	}

	@Test
	void aReplyWithoutSourcesMustBeShort() {
		assertTrue(ConversationReply.fits("Hi!"));
		assertTrue(ConversationReply.fits("\uD83D\uDE00".repeat(ConversationReply.MAX_LENGTH)), "counted in characters");
		assertFalse(ConversationReply.fits("a".repeat(ConversationReply.MAX_LENGTH + 1)));
		assertFalse(ConversationReply.fits(""));
	}

	@Test
	void citationsCanBeFoundAndRemoved() {
		assertTrue(Citations.hasCitations("See [1]."));
		assertTrue(Citations.hasCitations("See [12, 3]."));
		assertFalse(Citations.hasCitations("Use [x] or [] here."));
		assertEquals("See it. And this.", Citations.strip("See it [1][2]. And this [3, 4]."));
	}

	@Test
	void theTwoSearchesKeepEachExcerptOnceWithItsNearerDistance() {
		var a = UUID.randomUUID();
		var b = UUID.randomUUID();
		var c = UUID.randomUUID();
		var alone = List.of(excerpt(a, 0.30), excerpt(b, 0.50));
		var followUp = List.of(excerpt(b, 0.20), excerpt(c, 0.40));

		var merged = AssistantContexts.nearest(alone, followUp);

		assertEquals(List.of(b, a, c), merged.stream().map(KnowledgeExcerpt::chunkId).toList());
		assertEquals(List.of(0.20, 0.30, 0.40), merged.stream().map(KnowledgeExcerpt::distance).toList());
	}

	@Test
	void theMergedSearchesKeepAtMostFiveExcerpts() {
		var alone = new ArrayList<KnowledgeExcerpt>();
		var followUp = new ArrayList<KnowledgeExcerpt>();
		for (int i = 0; i < 5; i++) {
			alone.add(excerpt(UUID.randomUUID(), 0.1 + i / 100.0));
			followUp.add(excerpt(UUID.randomUUID(), 0.2 + i / 100.0));
		}

		var merged = AssistantContexts.nearest(alone, followUp);

		assertEquals(AssistantContexts.MAX_EXCERPTS, merged.size());
		assertEquals(alone, merged);
	}

	@Test
	void theTitleIsTheFirstQuestionOnOneLineCutToEightyCharacters() {
		assertEquals("How do I reset it?", Conversations.titleOf("  How do I\n\treset   it?  "));
		var eighty = "a".repeat(80);
		assertEquals(eighty, Conversations.titleOf(eighty));
		assertEquals("a".repeat(79) + "…", Conversations.titleOf("a".repeat(81)));
		var emoji = "\uD83D\uDE00".repeat(100);
		var title = Conversations.titleOf(emoji);
		assertEquals(80, title.codePointCount(0, title.length()), "counted in characters, not in UTF-16 units");
		assertEquals("a".repeat(78) + "…", Conversations.titleOf("a".repeat(78) + " " + "b".repeat(10)));
	}

	@Test
	void theStoredReferencesHoldOnlyNumbersAndIds() {
		var document = UUID.randomUUID();
		var chunk = UUID.randomUUID();
		assertEquals("[]", ConversationStore.sourcesJson(List.of()));
		assertEquals("[{\"number\":2,\"document_id\":\"" + document + "\",\"chunk_id\":\"" + chunk + "\"}]",
				ConversationStore.sourcesJson(List.of(new ConversationStore.SourceRef(2, document, chunk))));
	}

	private static KnowledgeExcerpt excerpt(UUID chunkId, double distance) {
		return new KnowledgeExcerpt(UUID.randomUUID(), "Title", KnowledgeSourceType.ARTICLE, chunkId, 0, null, "Text",
				distance);
	}
}
