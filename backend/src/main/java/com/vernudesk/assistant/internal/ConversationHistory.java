package com.vernudesk.assistant.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The earlier turns of the conversation sent to the model with a question (VD-S5-12, ADR-0014
 * section 1), trimmed so that the model gets at most {@value #MAX_TURNS} turns and
 * {@value #MAX_CHARACTERS} characters. Since VD-S5-13 (ADR-0015 section 7) they are read from the
 * member's saved conversation, not sent by the browser; they are still checked, as a defence.
 *
 * <p>The history is untrusted: it holds what the member wrote and what the model answered, so it
 * gives access to nothing. Authorization and retrieval come from the membership, never from it.
 * The prompt escapes it and treats it as data.
 */
final class ConversationHistory {

	/** The most turns sent to the model: the newest ones. */
	static final int MAX_TURNS = 4;

	/** The most characters of the turns sent to the model, questions and answers together. */
	static final int MAX_CHARACTERS = 6_000;

	/** The most turns accepted; more is a mistake, not a long conversation. */
	static final int MAX_RECEIVED_TURNS = 20;

	/** The longest answer kept of a turn; a longer one is cut. One turn always fits the total. */
	static final int MAX_ANSWER_LENGTH = 4_000;

	private ConversationHistory() {
	}

	/**
	 * One earlier turn, as the panel showed it.
	 *
	 * @param question the member's question
	 * @param answer the answer shown, without its sources; {@code null} or blank when there was no
	 *        answer (no evidence)
	 * @param conversational whether the model took it as conversation (a greeting or thanks,
	 *        outcome {@code CONVERSATION}); such a question names no topic, so a follow-up is not
	 *        searched with it (VD-053)
	 */
	record Turn(String question, String answer, boolean conversational) {

		/** A turn about the knowledge base: answered, or with no evidence. */
		Turn(String question, String answer) {
			this(question, answer, false);
		}
	}

	/**
	 * The question a follow-up refers to: that of the newest turn the model did not take as
	 * conversation, or empty when there is none, so that "thanks!" between a question and its
	 * follow-up does not hide the topic (VD-053).
	 *
	 * @param turns the turns sent to the model, oldest first
	 */
	static Optional<String> topicQuestion(List<Turn> turns) {
		for (int index = turns.size() - 1; index >= 0; index--) {
			if (!turns.get(index).conversational()) {
				return Optional.of(turns.get(index).question());
			}
		}
		return Optional.empty();
	}

	/**
	 * The turns to send to the model, oldest first: the newest {@value #MAX_TURNS}, with their
	 * citations removed, dropping the oldest until they fit {@value #MAX_CHARACTERS} characters.
	 * Citations are removed so that their numbers are not confused with those of the new excerpts.
	 *
	 * @param received the turns as sent, oldest first; {@code null} for none
	 * @throws InvalidQuestionException with more than {@value #MAX_RECEIVED_TURNS} turns, a missing
	 *         turn, or a turn whose question is blank or longer than a question may be
	 */
	static List<Turn> of(List<Turn> received) {
		if (received == null || received.isEmpty()) {
			return List.of();
		}
		if (received.size() > MAX_RECEIVED_TURNS) {
			throw new InvalidQuestionException("The history can have at most %d turns".formatted(MAX_RECEIVED_TURNS));
		}
		var turns = new ArrayList<Turn>();
		for (var turn : received) {
			var question = turn == null || turn.question() == null ? "" : turn.question().strip();
			if (question.isEmpty() || length(question) > AssistantContexts.MAX_QUESTION_LENGTH) {
				throw new InvalidQuestionException("Each turn of the history needs a question of 1 to %d characters"
					.formatted(AssistantContexts.MAX_QUESTION_LENGTH));
			}
			turns.add(new Turn(question, answerOf(turn.answer()), turn.conversational()));
		}
		var kept = new ArrayList<>(turns.subList(Math.max(0, turns.size() - MAX_TURNS), turns.size()));
		while (characters(kept) > MAX_CHARACTERS) {
			kept.removeFirst();
		}
		return List.copyOf(kept);
	}

	private static String answerOf(String answer) {
		if (answer == null) {
			return null;
		}
		var text = Citations.strip(answer).strip();
		if (text.isEmpty()) {
			return null;
		}
		if (length(text) > MAX_ANSWER_LENGTH) {
			text = text.substring(0, text.offsetByCodePoints(0, MAX_ANSWER_LENGTH - 1)) + "…";
		}
		return text;
	}

	private static int characters(List<Turn> turns) {
		return turns.stream()
			.mapToInt(turn -> length(turn.question()) + (turn.answer() == null ? 0 : length(turn.answer())))
			.sum();
	}

	private static int length(String text) {
		return text.codePointCount(0, text.length());
	}
}
