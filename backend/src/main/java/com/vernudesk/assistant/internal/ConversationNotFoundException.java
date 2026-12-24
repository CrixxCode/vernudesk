package com.vernudesk.assistant.internal;

/**
 * No conversation with that id is visible to the member (VD-S5-13, ADR-0015): it does not exist,
 * it belongs to another member or organization, it expired, or it was created as staff and the
 * member is a customer now. All of these answer 404 alike, so that nothing tells them apart.
 */
class ConversationNotFoundException extends RuntimeException {

	ConversationNotFoundException() {
		super("No such conversation");
	}
}
