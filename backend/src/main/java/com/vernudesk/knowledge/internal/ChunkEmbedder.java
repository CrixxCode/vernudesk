package com.vernudesk.knowledge.internal;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions.TaskType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.google.genai.errors.ApiException;

/**
 * Turns chunk texts into vectors with the configured {@link EmbeddingModel} (ADR-0011, VD-047),
 * outside any transaction: it calls an external service.
 *
 * <p>Texts go in batches of at most {@value #BATCH_SIZE}, one request each, to spend as little of
 * the free quota as possible. Every vector must have {@value #DIMENSIONS} finite values, the size
 * of the database column. A request the provider rejects as invalid (HTTP 400) is a problem with
 * the content and fails the document; anything else (quota exhausted, rejected key, server or
 * network errors) is thrown as is, and the indexing queue retries it. Only the chunk texts are
 * sent: no names, addresses or identifiers.
 */
@Component
class ChunkEmbedder {

	/** The size of {@code knowledge_chunk_embeddings.embedding}; changing it takes a migration. */
	static final int DIMENSIONS = 768;
	static final int BATCH_SIZE = 100;

	private final ObjectProvider<EmbeddingModel> models;
	private final String modelName;

	ChunkEmbedder(ObjectProvider<EmbeddingModel> models, @Value("${vernudesk.knowledge.embeddings.model}") String modelName) {
		this.models = models;
		this.modelName = modelName;
	}

	/** Whether an embedding model is configured; without one, nothing can be indexed. */
	boolean isAvailable() {
		return models.getIfAvailable() != null;
	}

	/** The model name stored with each vector, so that vectors of different models never mix. */
	String modelName() {
		return modelName;
	}

	/** One vector per text, in the same order. */
	List<float[]> embed(List<String> texts) {
		if (texts.isEmpty()) {
			return List.of();
		}
		var model = models.getIfAvailable();
		if (model == null) {
			throw new IllegalStateException("No embedding model is configured");
		}
		var vectors = new ArrayList<float[]>(texts.size());
		for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
			var batch = texts.subList(start, Math.min(start + BATCH_SIZE, texts.size()));
			List<float[]> embedded;
			try {
				embedded = model.embed(batch);
			}
			catch (RuntimeException ex) {
				if (isRejectedInput(ex)) {
					throw IndexingFailure.rejectedByEmbeddingProvider();
				}
				throw ex;
			}
			if (embedded.size() != batch.size()) {
				throw new IllegalStateException("The embedding model returned %d vectors for %d texts"
					.formatted(embedded.size(), batch.size()));
			}
			embedded.forEach(ChunkEmbedder::check);
			vectors.addAll(embedded);
		}
		return vectors;
	}

	/**
	 * The vector of a question (VD-S4-02), comparable with the chunks' because it comes from the
	 * same model and size. It is asked for as a query ({@code RETRIEVAL_QUERY}), the counterpart
	 * of the {@code RETRIEVAL_DOCUMENT} vectors of the chunks. The options name the model and the
	 * size again because they replace the model's own, and without a model they would bring Spring
	 * AI's default one. Provider errors are thrown as they are: for a question, the caller decides.
	 */
	float[] embedQuery(String question) {
		var model = models.getIfAvailable();
		if (model == null) {
			throw new IllegalStateException("No embedding model is configured");
		}
		var options = GoogleGenAiTextEmbeddingOptions.builder()
			.model(modelName)
			.dimensions(DIMENSIONS)
			.taskType(TaskType.RETRIEVAL_QUERY)
			.build();
		var response = model.call(new EmbeddingRequest(List.of(question), options));
		if (response == null || response.getResults().size() != 1) {
			throw new IllegalStateException("The embedding model did not return one vector for the question");
		}
		var vector = response.getResults().get(0).getOutput();
		check(vector);
		return vector;
	}

	private static void check(float[] vector) {
		if (vector.length != DIMENSIONS) {
			throw new IllegalStateException(
					"The embedding model returned %d dimensions instead of %d".formatted(vector.length, DIMENSIONS));
		}
		for (float value : vector) {
			if (!Float.isFinite(value)) {
				throw new IllegalStateException("The embedding model returned a value that is not a number");
			}
		}
	}

	/** A 400 from the provider: retrying the same text would fail again. */
	private static boolean isRejectedInput(Throwable ex) {
		for (var cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof ApiException api) {
				return api.code() == 400;
			}
		}
		return false;
	}
}
