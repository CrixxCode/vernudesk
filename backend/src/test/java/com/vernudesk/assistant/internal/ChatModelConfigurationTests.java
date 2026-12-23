package com.vernudesk.assistant.internal;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.common.GoogleGenAiThinkingLevel;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The assistant's chat model exists only with an API key, so the backend starts without one, and
 * it is the free Flash-Lite model with the settings of ADR-0013 (VD-050): low temperature, minimal
 * thinking, a cap on the answer, no tools and no Google Search. No request is sent.
 */
class ChatModelConfigurationTests {

	// The conversions of a Spring Boot application, such as PT30S into a Duration.
	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withInitializer(context -> context.getBeanFactory()
			.setConversionService(ApplicationConversionService.getSharedInstance()))
		.withUserConfiguration(ChatModelConfiguration.class)
		.withPropertyValues("vernudesk.assistant.chat.model=gemini-3.5-flash-lite",
				"vernudesk.assistant.chat.temperature=0.2", "vernudesk.assistant.chat.max-output-tokens=1024",
				"vernudesk.assistant.chat.thinking-level=MINIMAL", "vernudesk.assistant.chat.timeout=PT30S");

	@Test
	void withoutAKeyThereIsNoModel() {
		contextRunner.run(context -> assertTrue(context.getBeansOfType(ChatModel.class).isEmpty()));
		contextRunner.withPropertyValues("vernudesk.assistant.chat.api-key=   ")
			.run(context -> assertFalse(context.containsBean("assistantChatModel")));
	}

	@Test
	void withAKeyTheModelIsTheFreeFlashLiteWithoutToolsOrSearch() {
		contextRunner.withPropertyValues("vernudesk.assistant.chat.api-key=test-key-not-real").run(context -> {
			var options = context.getBean(GoogleGenAiChatModel.class).getOptions();
			assertEquals("gemini-3.5-flash-lite", options.getModel());
			assertEquals(0.2, options.getTemperature());
			assertEquals(1024, options.getMaxOutputTokens());
			assertEquals(GoogleGenAiThinkingLevel.MINIMAL, options.getThinkingLevel());
			assertEquals(Boolean.FALSE, options.getGoogleSearchRetrieval());
			var tools = options.getToolCallbacks();
			assertTrue(tools == null || tools.isEmpty(), "the model cannot act on anything");
		});
	}
}
