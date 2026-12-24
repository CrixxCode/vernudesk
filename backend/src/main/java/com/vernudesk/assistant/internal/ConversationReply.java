package com.vernudesk.assistant.internal;

import java.util.regex.Pattern;

/**
 * A reply of the model that needs no source (VD-S5-12, ADR-0014 section 3): a greeting, thanks, a
 * goodbye or what the assistant can do. The model marks it with {@value #MARKER} at the start; the
 * server removes the mark and keeps such a reply short, since it may state no fact about the
 * product, its policies or its procedures. A reply that cites excerpts is an answer, not a
 * conversation, and goes through the citation check like any other.
 */
final class ConversationReply {

	/** The mark the model writes before a reply without sources. */
	static final String MARKER = "CHAT:";

	/** The longest reply without sources, in characters; a longer one is not shown. */
	static final int MAX_LENGTH = 400;

	/** The mark at the start, perhaps in bold or code as Markdown writes it. */
	private static final Pattern MARKED = Pattern.compile("^\\s*[*_`]*CHAT[*_`]*\\s*:[*_`]*\\s*");

	private ConversationReply() {
	}

	/** The text after the mark, stripped; {@code null} if the reply does not start with it. */
	static String textOf(String reply) {
		var matcher = MARKED.matcher(reply);
		return matcher.find() ? reply.substring(matcher.end()).strip() : null;
	}

	/** Whether a reply without sources can be shown: not empty, and at most {@value #MAX_LENGTH} characters. */
	static boolean fits(String text) {
		return !text.isEmpty() && text.codePointCount(0, text.length()) <= MAX_LENGTH;
	}
}
