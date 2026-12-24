package com.vernudesk.assistant.internal;

/**
 * The conversation already has the most turns it may have, {@value Conversations#MAX_TURNS}
 * (VD-S5-13, ADR-0015 section 5): the panel proposes to start another one.
 */
class ConversationFullException extends RuntimeException {

	ConversationFullException() {
		super("The conversation is full");
	}
}
