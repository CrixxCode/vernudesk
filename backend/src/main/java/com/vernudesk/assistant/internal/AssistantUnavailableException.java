package com.vernudesk.assistant.internal;

/**
 * The chat model could not answer: there is none configured, or the provider failed (ADR-0013).
 * The message never carries the question, the passages or the answer.
 */
class AssistantUnavailableException extends RuntimeException {

	AssistantUnavailableException(String message) {
		super(message);
	}

	AssistantUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}
}
