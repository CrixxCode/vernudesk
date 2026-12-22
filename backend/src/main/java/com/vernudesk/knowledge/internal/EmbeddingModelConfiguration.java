package com.vernudesk.knowledge.internal;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.google.genai.embedding.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingModel;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions.TaskType;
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

/**
 * The embedding model of the knowledge base: Gemini on its free tier (ADR-0011, VD-047), built
 * only when {@value #API_KEY_PROPERTY} has a value. Without a key the backend still starts and the
 * indexer leaves the queue alone ({@link ChunkEmbedder#isAvailable()}), which is why this class
 * replaces the auto-configuration of Spring AI's starter: that one fails at startup without a key.
 *
 * <p>The key belongs to a Google project without billing, so it can never cause charges. The
 * model does not retry on its own: the indexing queue already retries with its waits (ADR-0010),
 * and a retry loop here would hold the indexer for minutes when the free quota runs out.
 */
@Configuration(proxyBeanMethods = false)
class EmbeddingModelConfiguration {

	static final String API_KEY_PROPERTY = "vernudesk.knowledge.embeddings.api-key";

	@Bean
	@Conditional(ApiKeyConfigured.class)
	EmbeddingModel knowledgeEmbeddingModel(@Value("${" + API_KEY_PROPERTY + "}") String apiKey,
			@Value("${vernudesk.knowledge.embeddings.model}") String model) {
		var connection = GoogleGenAiEmbeddingConnectionDetails.builder().apiKey(apiKey.strip()).build();
		var options = GoogleGenAiTextEmbeddingOptions.builder()
			.model(model)
			.taskType(TaskType.RETRIEVAL_DOCUMENT)
			.dimensions(ChunkEmbedder.DIMENSIONS)
			.build();
		return new GoogleGenAiTextEmbeddingModel(connection, options, new RetryTemplate(RetryPolicy.withMaxRetries(0)));
	}

	/** Matches when the API key property holds more than blanks. */
	static class ApiKeyConfigured implements Condition {

		@Override
		public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
			return StringUtils.hasText(context.getEnvironment().getProperty(API_KEY_PROPERTY));
		}
	}
}
