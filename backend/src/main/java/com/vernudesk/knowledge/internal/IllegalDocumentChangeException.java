package com.vernudesk.knowledge.internal;

/** A change that the life cycle of a knowledge document does not allow. */
class IllegalDocumentChangeException extends RuntimeException {

	IllegalDocumentChangeException(String message) {
		super(message);
	}
}
