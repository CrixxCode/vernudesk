package com.vernudesk.knowledge.internal;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions.TaskType;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import com.google.genai.errors.ClientException;
import com.google.genai.errors.ServerException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How chunk texts become vectors (ADR-0011, VD-047): batches of at most 100, vectors of the
 * column's size, a rejected text as a permanent failure and every other error left to the
 * queue's retries. A question (VD-S4-02) is one request for one vector, asked for as a query.
 */
class ChunkEmbedderTests {

	private static final String MODEL = "gemini-embedding-001";

	@Test
	void textsGoInBatchesOfAtMostOneHundredAndKeepTheirOrder() {
		var model = new FakeEmbeddingModel();
		var texts = IntStream.range(0, 250).mapToObj(i -> "chunk " + i).toList();

		var vectors = embedderWith(model).embed(texts);

		assertEquals(List.of(100, 100, 50), model.requestSizes);
		assertEquals(250, vectors.size());
		for (int i = 0; i < texts.size(); i++) {
			assertArrayEquals(FakeEmbeddingModel.vectorOf(texts.get(i)), vectors.get(i));
		}
	}

	@Test
	void noTextsMeansNoRequest() {
		var model = new FakeEmbeddingModel();

		assertTrue(embedderWith(model).embed(List.of()).isEmpty());
		assertTrue(model.requestSizes.isEmpty());
	}

	@Test
	void aTextTheProviderRejectsFailsTheDocumentForGood() {
		var embedder = embedderWith(failing(new ClientException(400, "INVALID_ARGUMENT", "bad input")));

		var failure = assertThrows(IndexingFailure.class, () -> embedder.embed(List.of("text")));
		assertEquals("The embedding provider rejected the text of the document.", failure.reason());
	}

	@Test
	void quotaKeyAndServerErrorsAreLeftToTheQueueRetries() {
		for (var error : List.of(new ClientException(429, "RESOURCE_EXHAUSTED", "quota"),
				new ClientException(403, "PERMISSION_DENIED", "key"), new ServerException(503, "UNAVAILABLE", "down"))) {
			var embedder = embedderWith(failing(error));

			assertSame(error, assertThrows(RuntimeException.class, () -> embedder.embed(List.of("text"))));
		}
	}

	@Test
	void vectorsOfAnotherSizeOrWithoutNumbersAreRejected() {
		var shorter = embedderWith(returning(new float[ChunkEmbedder.DIMENSIONS - 1]));
		assertThrows(IllegalStateException.class, () -> shorter.embed(List.of("text")));

		var notANumber = new float[ChunkEmbedder.DIMENSIONS];
		notANumber[3] = Float.NaN;
		var invalid = embedderWith(returning(notANumber));
		assertThrows(IllegalStateException.class, () -> invalid.embed(List.of("text")));
	}

	@Test
	void aMissingVectorIsAnError() {
		var embedder = embedderWith(returning(FakeEmbeddingModel.vectorOf("one")));

		assertThrows(IllegalStateException.class, () -> embedder.embed(List.of("one", "two")));
	}

	@Test
	void aQuestionIsOneRequestAskedForAsAQueryWithTheConfiguredModelAndSize() {
		var sent = new AtomicReference<EmbeddingRequest>();
		var vector = FakeEmbeddingModel.vectorOf("How do I reset my password?");
		var model = new StubModel() {
			@Override
			public EmbeddingResponse call(EmbeddingRequest request) {
				sent.set(request);
				return new EmbeddingResponse(List.of(new Embedding(vector, 0)));
			}
		};

		assertArrayEquals(vector, embedderWith(model).embedQuery("How do I reset my password?"));

		assertEquals(List.of("How do I reset my password?"), sent.get().getInstructions());
		var options = (GoogleGenAiTextEmbeddingOptions) sent.get().getOptions();
		assertEquals(TaskType.RETRIEVAL_QUERY, options.getTaskType());
		assertEquals(MODEL, options.getModel(), "never Spring AI's default model");
		assertEquals(ChunkEmbedder.DIMENSIONS, options.getDimensions());
	}

	@Test
	void aQuestionVectorIsCheckedLikeAnyOtherAndProviderErrorsAreThrownAsTheyAre() {
		var shorter = embedderWith(returning(new float[ChunkEmbedder.DIMENSIONS - 1]));
		assertThrows(IllegalStateException.class, () -> shorter.embedQuery("question"));

		var error = new ClientException(429, "RESOURCE_EXHAUSTED", "quota");
		assertSame(error, assertThrows(RuntimeException.class, () -> embedderWith(failing(error)).embedQuery("question")));

		var none = new StubModel() {
			@Override
			public EmbeddingResponse call(EmbeddingRequest request) {
				return new EmbeddingResponse(List.of());
			}
		};
		assertThrows(IllegalStateException.class, () -> embedderWith(none).embedQuery("question"));
	}

	@Test
	void withoutAModelNothingCanBeEmbedded() {
		var embedder = new ChunkEmbedder(new StaticListableBeanFactory().getBeanProvider(EmbeddingModel.class), MODEL);

		assertFalse(embedder.isAvailable());
		assertThrows(IllegalStateException.class, () -> embedder.embed(List.of("text")));
		assertThrows(IllegalStateException.class, () -> embedder.embedQuery("question"));
	}

	private static ChunkEmbedder embedderWith(EmbeddingModel model) {
		var beans = new StaticListableBeanFactory();
		beans.addBean("embeddingModel", model);
		var embedder = new ChunkEmbedder(beans.getBeanProvider(EmbeddingModel.class), MODEL);
		assertTrue(embedder.isAvailable());
		assertEquals(MODEL, embedder.modelName());
		return embedder;
	}

	private static EmbeddingModel failing(RuntimeException error) {
		return new StubModel() {
			@Override
			public EmbeddingResponse call(EmbeddingRequest request) {
				throw error;
			}
		};
	}

	/** Always answers with one vector, whatever the number of texts. */
	private static EmbeddingModel returning(float[] vector) {
		return new StubModel() {
			@Override
			public EmbeddingResponse call(EmbeddingRequest request) {
				return new EmbeddingResponse(List.of(new Embedding(vector, 0)));
			}
		};
	}

	private abstract static class StubModel implements EmbeddingModel {

		@Override
		public float[] embed(Document document) {
			throw new UnsupportedOperationException();
		}
	}
}
