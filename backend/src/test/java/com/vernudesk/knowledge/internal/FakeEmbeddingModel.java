package com.vernudesk.knowledge.internal;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * An embedding model for tests: no network, no key, and the same vector for the same text, so
 * tests can tell which vector belongs to which chunk. It records the size of every request.
 * Import {@link Configuration} into a test to give the indexer a model (ADR-0011).
 */
class FakeEmbeddingModel implements EmbeddingModel {

	final List<Integer> requestSizes = new CopyOnWriteArrayList<>();

	@Override
	public EmbeddingResponse call(EmbeddingRequest request) {
		requestSizes.add(request.getInstructions().size());
		var embeddings = new ArrayList<Embedding>();
		for (int i = 0; i < request.getInstructions().size(); i++) {
			embeddings.add(new Embedding(vectorOf(request.getInstructions().get(i)), i));
		}
		return new EmbeddingResponse(embeddings);
	}

	@Override
	public float[] embed(Document document) {
		return vectorOf(document.getText());
	}

	@Override
	public int dimensions() {
		return ChunkEmbedder.DIMENSIONS;
	}

	/** A deterministic vector of the right size, derived from the text. */
	static float[] vectorOf(String text) {
		var random = new Random(java.util.Arrays.hashCode(text.getBytes(StandardCharsets.UTF_8)));
		var vector = new float[ChunkEmbedder.DIMENSIONS];
		for (int i = 0; i < vector.length; i++) {
			vector[i] = random.nextFloat() * 2 - 1;
		}
		return vector;
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Configuration {

		@Bean
		FakeEmbeddingModel fakeEmbeddingModel() {
			return new FakeEmbeddingModel();
		}
	}
}
