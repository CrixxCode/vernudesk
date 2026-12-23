package com.vernudesk.assistant.internal;

import java.time.Duration;

import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.google.genai.common.GoogleGenAiThinkingLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;

/**
 * The assistant's chat model: Gemini on its free tier (ADR-0013, VD-050), from the same Google
 * project without billing as the embeddings, so it can never cause charges. It is built only when
 * {@value #API_KEY_PROPERTY} has a value; without one the backend starts and the assistant says it
 * is not available, which is why this replaces the auto-configuration of Spring AI's starter.
 *
 * <p>The model only receives text and returns text: no tools and no Google Search, so it cannot
 * act on tickets or bring content from outside the organization. It never retries, neither in
 * Spring AI nor in Google's client: someone is waiting for the answer, and a failure is reported
 * at once. A request that takes longer than the timeout fails.
 */
@Configuration(proxyBeanMethods = false)
class ChatModelConfiguration {

	static final String API_KEY_PROPERTY = "vernudesk.assistant.chat.api-key";

	@Bean
	@Conditional(ApiKeyConfigured.class)
	GoogleGenAiChatModel assistantChatModel(@Value("${" + API_KEY_PROPERTY + "}") String apiKey,
			@Value("${vernudesk.assistant.chat.model}") String model,
			@Value("${vernudesk.assistant.chat.temperature}") double temperature,
			@Value("${vernudesk.assistant.chat.max-output-tokens}") int maxOutputTokens,
			@Value("${vernudesk.assistant.chat.thinking-level}") GoogleGenAiThinkingLevel thinkingLevel,
			@Value("${vernudesk.assistant.chat.timeout}") Duration timeout) {
		var http = HttpOptions.builder()
			.timeout(Math.toIntExact(timeout.toMillis()))
			.retryOptions(HttpRetryOptions.builder().attempts(1).build())
			.build();
		var client = Client.builder().apiKey(apiKey.strip()).httpOptions(http).build();
		var options = GoogleGenAiChatOptions.builder()
			.model(model)
			.temperature(temperature)
			.maxOutputTokens(maxOutputTokens)
			.thinkingLevel(thinkingLevel)
			.googleSearchRetrieval(false)
			.build();
		return GoogleGenAiChatModel.builder()
			.genAiClient(client)
			.options(options)
			.retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0)))
			.build();
	}

	/** Matches when the API key property holds more than blanks. */
	static class ApiKeyConfigured implements Condition {

		@Override
		public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
			return StringUtils.hasText(context.getEnvironment().getProperty(API_KEY_PROPERTY));
		}
	}
}
