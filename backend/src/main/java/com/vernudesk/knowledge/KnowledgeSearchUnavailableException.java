package com.vernudesk.knowledge;

/**
 * The question could not be searched: there is no embedding model, or the provider did not turn
 * the question into a vector (quota exhausted, timeout, server error). It says nothing about the
 * question or the library, so it can be reported as "the assistant is not available now".
 */
public class KnowledgeSearchUnavailableException extends RuntimeException {

	public KnowledgeSearchUnavailableException(String message) {
		super(message);
	}

	public KnowledgeSearchUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}
}
