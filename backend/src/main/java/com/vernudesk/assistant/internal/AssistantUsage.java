package com.vernudesk.assistant.internal;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.google.genai.errors.ApiException;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * What the backend keeps of each question to the assistant (ADR-0013 section 5, VD-050): one log
 * line and a few Micrometer metrics, never its content. The line carries the organization, the
 * role, the outcome, the model, how many excerpts were retrieved, sent and cited, how many
 * citations were removed, the tokens, the latencies and a reason; never the question, the excerpts,
 * the answer, the prompt, the account or the key. The reason of a failure of the provider is its
 * HTTP code or the kind of error, never its message, which could echo the request.
 *
 * <p>The metrics have no organization tag, which would make one series per organization: questions
 * by outcome and role, latency of the search and of the model, and tokens by kind. With a free
 * model the cost is measured in tokens and in questions spent.
 */
@Component
class AssistantUsage {

	private static final Logger log = LoggerFactory.getLogger(AssistantUsage.class);

	private final MeterRegistry meters;
	private final String model;

	AssistantUsage(MeterRegistry meters, @Value("${vernudesk.assistant.chat.model}") String model) {
		this.meters = meters;
		this.model = model;
	}

	/** The model answered with the excerpts it was given. */
	void answered(AssistantContext context, AssistantModel.ModelReply reply, Citations.Verified citations) {
		record(new Entry(context.organizationId(), context.role(), Outcome.ANSWERED, context.retrieved(),
				context.excerpts().size(), citations.cited().size(), citations.removed(), reply.tokens(),
				context.retrievalLatency(), reply.latency(), reply.finishReason(), null));
	}

	/**
	 * The knowledge does not answer the question.
	 *
	 * @param reply what the model answered, or {@code null} if it was not asked
	 */
	void noEvidence(AssistantContext context, NoEvidence reason, AssistantModel.ModelReply reply) {
		record(new Entry(context.organizationId(), context.role(), Outcome.NO_EVIDENCE, context.retrieved(),
				context.excerpts().size(), 0, 0, reply == null ? null : reply.tokens(), context.retrievalLatency(),
				reply == null ? null : reply.latency(), reply == null ? null : reply.finishReason(), reason.name()));
	}

	/** One of the assistant's own limits refused the question. */
	void limited(UUID organizationId, String role, AssistantLimits.Limit limit) {
		record(new Entry(organizationId, role, Outcome.LIMITED, 0, 0, 0, 0, null, null, null, null, limit.name()));
	}

	/** No chat or embedding model is configured: there is no key. */
	void notConfigured(UUID organizationId, String role) {
		record(new Entry(organizationId, role, Outcome.UNAVAILABLE, 0, 0, 0, 0, null, null, null, null,
				"NOT_CONFIGURED"));
	}

	/** The search of the excerpts failed, before the chat model was asked. */
	void unavailable(UUID organizationId, String role, Duration retrievalLatency, AssistantUnavailableException ex) {
		record(new Entry(organizationId, role, Outcome.UNAVAILABLE, 0, 0, 0, 0, null, retrievalLatency, null, null,
				failureOf(ex)));
	}

	/** The chat model did not answer. */
	void unavailable(AssistantContext context, AssistantUnavailableException ex) {
		record(new Entry(context.organizationId(), context.role(), Outcome.UNAVAILABLE, context.retrieved(),
				context.excerpts().size(), 0, 0, null, context.retrievalLatency(), null, null, failureOf(ex)));
	}

	/** The chat model answered without text, for example when its safety filters stopped it. */
	void emptyAnswer(AssistantContext context, AssistantModel.ModelReply reply) {
		record(new Entry(context.organizationId(), context.role(), Outcome.ERROR, context.retrieved(),
				context.excerpts().size(), 0, 0, reply.tokens(), context.retrievalLatency(), reply.latency(),
				reply.finishReason(), "EMPTY_ANSWER"));
	}

	private void record(Entry entry) {
		log.info(
				"Assistant question: outcome={} organization={} role={} model={} retrieved={} excerpts={} cited={} "
						+ "removedCitations={} inputTokens={} outputTokens={} thinkingTokens={} retrievalMs={} modelMs={} "
						+ "finishReason={} reason={}",
				entry.outcome(), entry.organizationId(), entry.role(), model, entry.retrieved(), entry.excerpts(),
				entry.cited(), entry.removedCitations(),
				dash(entry.tokens() == null ? null : entry.tokens().input()),
				dash(entry.tokens() == null ? null : entry.tokens().output()),
				dash(entry.tokens() == null ? null : entry.tokens().thinking()), millis(entry.retrievalLatency()),
				millis(entry.modelLatency()), dash(entry.finishReason()), dash(entry.reason()));

		Counter.builder("vernudesk.assistant.questions")
			.description("Questions to the assistant, by outcome and role")
			.tag("outcome", entry.outcome().name())
			.tag("role", Objects.requireNonNullElse(entry.role(), "UNKNOWN"))
			.register(meters)
			.increment();
		if (entry.retrievalLatency() != null && !entry.retrievalLatency().isZero()) {
			Timer.builder("vernudesk.assistant.retrieval")
				.description("Time to search the authorized excerpts of a question")
				.register(meters)
				.record(entry.retrievalLatency());
		}
		if (entry.modelLatency() != null) {
			Timer.builder("vernudesk.assistant.model")
				.description("Time the chat model took to answer")
				.register(meters)
				.record(entry.modelLatency());
		}
		if (entry.tokens() != null) {
			tokens("input", entry.tokens().input());
			tokens("output", entry.tokens().output());
			tokens("thinking", entry.tokens().thinking());
		}
	}

	private void tokens(String kind, Integer count) {
		if (count != null) {
			DistributionSummary.builder("vernudesk.assistant.tokens")
				.description("Tokens of each answer of the chat model, by kind")
				.baseUnit("tokens")
				.tag("kind", kind)
				.register(meters)
				.record(count);
		}
	}

	/** The provider's HTTP code if it answered, else the kind of the first cause: never a message. */
	private static String failureOf(Throwable ex) {
		for (var cause = ex.getCause(); cause != null; cause = cause.getCause()) {
			if (cause instanceof ApiException api) {
				return "PROVIDER_" + api.code();
			}
		}
		var cause = ex.getCause();
		while (cause != null && cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		return cause == null ? "NO_ANSWER" : cause.getClass().getSimpleName();
	}

	private static Object dash(Object value) {
		return value == null ? "-" : value;
	}

	private static Object millis(Duration latency) {
		return latency == null ? "-" : latency.toMillis();
	}

	/** The outcome of a question, as the log line and the metrics name it. */
	enum Outcome {
		ANSWERED, NO_EVIDENCE, LIMITED, UNAVAILABLE, ERROR
	}

	/** Why the knowledge did not answer a question (VD-S4-06). */
	enum NoEvidence {

		/** No excerpt the member may read was close enough to the question; the model was not asked. */
		NO_EXCERPTS,

		/** The model said that the excerpts do not answer. */
		MODEL_FOUND_NONE,

		/** The model answered without citing any excerpt it was given. */
		UNCITED
	}

	/** @param reason why there was no answer or no evidence, or {@code null} when it was answered */
	private record Entry(UUID organizationId, String role, Outcome outcome, int retrieved, int excerpts, int cited,
			int removedCitations, AssistantModel.TokenCount tokens, Duration retrievalLatency, Duration modelLatency,
			String finishReason, String reason) {
	}
}
