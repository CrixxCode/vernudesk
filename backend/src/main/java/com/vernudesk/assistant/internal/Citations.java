package com.vernudesk.assistant.internal;

import java.util.ArrayList;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Checks the citations of an answer against the excerpts the model was given (VD-S4-06): a
 * citation can only point to an excerpt that was really retrieved and authorized for the member.
 * The instructions ask for {@code [1]} or {@code [1][2]}; lists such as {@code [1, 2]} are also
 * read and written in that form. A citation of a number no excerpt has is removed from the text,
 * so the member never sees a reference that cannot be checked.
 */
final class Citations {

	/** A citation group, with the blanks before it on the same line. */
	private static final Pattern GROUP = Pattern.compile("[ \\t]*\\[(\\d{1,3}(?:\\s*,\\s*\\d{1,3})*)]");

	/** The answer the model gives when the excerpts do not answer the question. */
	static final String NO_EVIDENCE = "NO_EVIDENCE";

	private Citations() {
	}

	/**
	 * @param excerpts how many excerpts the model was given, numbered from 1
	 */
	static Verified verify(String answer, int excerpts) {
		var cited = new TreeSet<Integer>();
		int removed = 0;
		var matcher = GROUP.matcher(answer);
		var text = new StringBuilder();
		while (matcher.find()) {
			var valid = new ArrayList<Integer>();
			for (var part : matcher.group(1).split(",")) {
				int number = Integer.parseInt(part.strip());
				if (number < 1 || number > excerpts) {
					removed++;
				}
				else if (!valid.contains(number)) {
					valid.add(number);
				}
			}
			cited.addAll(valid);
			var blanks = matcher.group().substring(0, matcher.group().indexOf('['));
			var replacement = valid.isEmpty() ? ""
					: blanks + valid.stream().map(number -> "[" + number + "]").collect(Collectors.joining());
			matcher.appendReplacement(text, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(text);
		return new Verified(text.toString().strip(), cited, removed);
	}

	/** Whether the text has at least one citation group, valid or not. */
	static boolean hasCitations(String text) {
		return GROUP.matcher(text).find();
	}

	/**
	 * The text without any citation group: for an earlier answer sent back as history, whose
	 * numbers belonged to other excerpts (VD-S5-12).
	 */
	static String strip(String text) {
		return GROUP.matcher(text).replaceAll("");
	}

	/**
	 * Whether the model said that the excerpts do not answer: {@value #NO_EVIDENCE} alone, perhaps
	 * with punctuation or formatting around it.
	 */
	static boolean saysNoEvidence(String answer) {
		return answer.length() <= 40 && answer.replaceAll("[^A-Za-z_]", "").equalsIgnoreCase(NO_EVIDENCE);
	}

	/**
	 * An answer with only citations of real excerpts.
	 *
	 * @param cited the numbers of the excerpts it cites
	 * @param removed how many citations of numbers no excerpt has were removed
	 */
	record Verified(String text, Set<Integer> cited, int removed) {

		Verified {
			cited = Set.copyOf(cited);
		}
	}
}
