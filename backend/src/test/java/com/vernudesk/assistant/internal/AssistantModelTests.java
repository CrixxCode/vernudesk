package com.vernudesk.assistant.internal;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.metadata.GoogleGenAiUsage;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import com.google.genai.errors.ClientException;
import com.google.genai.types.GenerateContentResponseUsageMetadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the assistant sends to its chat model and what it keeps of the answer (ADR-0013, VD-050):
 * the instructions as a system message and one user message, no history; the text, how it ended,
 * the tokens and the latency; and any failure as {@link AssistantUnavailableException}, with
 * nothing of the request in its message.
 */
class AssistantModelTests {

	@Test
	void sendsTheInstructionsAndOneMessageAndKeepsTheTextTokensAndLatency() {
		var sent = new AtomicReference<Prompt>();
		var usage = GoogleGenAiUsage.from(GenerateContentResponseUsageMetadata.builder()
			.promptTokenCount(56)
			.candidatesTokenCount(13)
			.thoughtsTokenCount(4)
			.totalTokenCount(73)
			.build());
		var model = modelWith(prompt -> {
			sent.set(prompt);
			return response("  Open Settings.\n", "STOP", usage);
		});

		var reply = model.reply("Answer only from the excerpts.", "How do I reset my password?");

		var messages = sent.get().getInstructions();
		assertEquals(List.of(MessageType.SYSTEM, MessageType.USER),
				messages.stream().map(message -> message.getMessageType()).toList());
		assertEquals("Answer only from the excerpts.", messages.get(0).getText());
		assertEquals("How do I reset my password?", messages.get(1).getText());
		assertEquals("Open Settings.", reply.text());
		assertEquals("STOP", reply.finishReason());
		assertEquals(new AssistantModel.TokenCount(56, 13, 4), reply.tokens());
		assertFalse(reply.latency().isNegative());
	}

	@Test
	void tokensOfAnotherProviderHaveNoThinkingCountAndMissingOnesAreNull() {
		var plain = modelWith(prompt -> response("Yes.", "STOP", new DefaultUsage(10, 2))).reply("i", "m");
		assertEquals(new AssistantModel.TokenCount(10, 2, null), plain.tokens());

		var bare = modelWith(prompt -> new ChatResponse(List.of(new Generation(new AssistantMessage(null)))))
			.reply("i", "m");
		assertEquals("", bare.text());
		assertNull(bare.finishReason());
	}

	@Test
	void anyFailureOfTheProviderIsUnavailableWithoutTheRequestInTheMessage() {
		var error = new ClientException(429, "RESOURCE_EXHAUSTED", "quota");
		var model = modelWith(prompt -> {
			throw error;
		});

		var failure = assertThrows(AssistantUnavailableException.class,
				() -> model.reply("Secret instructions", "Secret question"));

		assertSame(error, failure.getCause());
		assertFalse(failure.getMessage().contains("Secret"));
		assertThrows(AssistantUnavailableException.class, () -> modelWith(prompt -> null).reply("i", "m"));
	}

	@Test
	void withoutAModelTheAssistantIsUnavailable() {
		var model = new AssistantModel(new StaticListableBeanFactory().getBeanProvider(ChatModel.class));

		assertFalse(model.isAvailable());
		assertThrows(AssistantUnavailableException.class, () -> model.reply("i", "m"));
	}

	private static AssistantModel modelWith(ChatModel chatModel) {
		var beans = new StaticListableBeanFactory();
		beans.addBean("chatModel", chatModel);
		var model = new AssistantModel(beans.getBeanProvider(ChatModel.class));
		assertTrue(model.isAvailable());
		return model;
	}

	private static ChatResponse response(String text, String finishReason,
			org.springframework.ai.chat.metadata.Usage usage) {
		var generation = new Generation(new AssistantMessage(text),
				ChatGenerationMetadata.builder().finishReason(finishReason).build());
		return new ChatResponse(List.of(generation), ChatResponseMetadata.builder().usage(usage).build());
	}
}
