package com.vernudesk.assistant.internal;

/**
 * The assistant cannot answer now (ADR-0013): no chat or embedding model is configured, or the
 * provider failed. The message never carries the question, the passages or the answer.
 */
class AssistantUnavailableException extends RuntimeException {

	AssistantUnavailableException(String message) {
		super(message);
	}

	AssistantUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}
}
