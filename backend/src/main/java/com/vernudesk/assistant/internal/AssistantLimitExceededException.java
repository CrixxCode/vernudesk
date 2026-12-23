package com.vernudesk.assistant.internal;

import java.time.Instant;

/**
 * A question went over one of the assistant's own limits (ADR-0013 section 3): it was not counted
 * and nothing was sent to the provider. The HTTP response is 429 and says when to ask again.
 */
class AssistantLimitExceededException extends RuntimeException {

	private final AssistantLimits.Limit limit;
	private final Instant retryAt;

	AssistantLimitExceededException(AssistantLimits.Limit limit, Instant retryAt) {
		super("The assistant limit " + limit + " was reached until " + retryAt);
		this.limit = limit;
		this.retryAt = retryAt;
	}

	AssistantLimits.Limit limit() {
		return limit;
	}

	/** When the limit frees up: the next midnight Pacific time, or the next minute. */
	Instant retryAt() {
		return retryAt;
	}
}
