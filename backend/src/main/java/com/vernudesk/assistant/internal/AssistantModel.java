package com.vernudesk.assistant.internal;

import java.time.Duration;
import java.util.List;

import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.metadata.GoogleGenAiUsage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * The one place the assistant talks to its chat model (ADR-0013, VD-050), outside any
 * transaction: it calls an external service. It sends the instructions and one message, and
 * returns the text with what the logs of the assistant may keep about it: tokens, latency and how
 * the answer ended, never the text itself.
 *
 * <p>Any failure of the provider (quota exhausted, timeout, rejected request, server or network
 * error) becomes {@link AssistantUnavailableException}, without retrying and without the content
 * of the request in its message.
 */
@Component
class AssistantModel {

	private final ObjectProvider<ChatModel> models;

	AssistantModel(ObjectProvider<ChatModel> models) {
		this.models = models;
	}

	/** Whether a chat model is configured; without a key there is none. */
	boolean isAvailable() {
		return models.getIfAvailable() != null;
	}

	ModelReply reply(String instructions, String message) {
		var model = models.getIfAvailable();
		if (model == null) {
			throw new AssistantUnavailableException("No chat model is configured");
		}
		long start = System.nanoTime();
		ChatResponse response;
		try {
			response = model.call(new Prompt(List.of(new SystemMessage(instructions), new UserMessage(message))));
		}
		catch (RuntimeException ex) {
			throw new AssistantUnavailableException("The chat model did not answer", ex);
		}
		var latency = Duration.ofNanos(System.nanoTime() - start);
		if (response == null || response.getResult() == null) {
			throw new AssistantUnavailableException("The chat model returned no answer");
		}
		var result = response.getResult();
		var text = result.getOutput().getText();
		var finishReason = result.getMetadata() == null ? null : result.getMetadata().getFinishReason();
		var usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
		return new ModelReply(text == null ? "" : text.strip(), finishReason, tokens(usage), latency);
	}

	private static TokenCount tokens(Usage usage) {
		if (usage == null) {
			return new TokenCount(null, null, null);
		}
		Integer thinking = usage instanceof GoogleGenAiUsage gemini ? gemini.getThoughtsTokenCount() : null;
		return new TokenCount(usage.getPromptTokens(), usage.getCompletionTokens(), thinking);
	}

	/**
	 * What the model answered.
	 *
	 * @param finishReason how the answer ended as the provider reports it (for example {@code STOP}
	 * or {@code MAX_TOKENS}), or {@code null} if it did not say
	 */
	record ModelReply(String text, String finishReason, TokenCount tokens, Duration latency) {
	}

	/** Tokens of one request, each {@code null} when the provider did not report it. */
	record TokenCount(Integer input, Integer output, Integer thinking) {
	}
}
