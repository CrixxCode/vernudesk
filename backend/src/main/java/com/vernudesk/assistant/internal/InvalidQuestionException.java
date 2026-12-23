package com.vernudesk.assistant.internal;

/**
 * The question is blank or longer than {@value AssistantContexts#MAX_QUESTION_LENGTH} characters
 * (ADR-0013 section 3). Checked before anything else, so it spends no quota; the message never
 * carries the question.
 */
class InvalidQuestionException extends RuntimeException {

	InvalidQuestionException(String message) {
		super(message);
	}
}
