package com.vernudesk.knowledge.internal;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingModel;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions.TaskType;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Gemini embedding model exists only with an API key, so the backend starts without one
 * (ADR-0011, VD-047), and asks for the vectors that fit the database column. No request is sent.
 */
class EmbeddingModelConfigurationTests {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withUserConfiguration(EmbeddingModelConfiguration.class)
		.withPropertyValues("vernudesk.knowledge.embeddings.model=gemini-embedding-001");

	@Test
	void withoutAKeyThereIsNoModel() {
		contextRunner.run(context -> assertFalse(context.containsBean("knowledgeEmbeddingModel")));
		contextRunner.withPropertyValues("vernudesk.knowledge.embeddings.api-key=   ")
			.run(context -> assertTrue(context.getBeansOfType(EmbeddingModel.class).isEmpty()));
	}

	@Test
	void withAKeyTheModelAsksForVectorsOfTheColumnSize() {
		contextRunner.withPropertyValues("vernudesk.knowledge.embeddings.api-key=test-key-not-real").run(context -> {
			var model = context.getBean(GoogleGenAiTextEmbeddingModel.class);
			assertEquals("gemini-embedding-001", model.options.getModel());
			assertEquals(ChunkEmbedder.DIMENSIONS, model.options.getDimensions());
			assertEquals(TaskType.RETRIEVAL_DOCUMENT, model.options.getTaskType());
		});
	}
}
