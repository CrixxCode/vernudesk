package com.vernudesk.knowledge.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.knowledge.internal.ChunkEmbeddingStore.ChunkVector;
import com.vernudesk.knowledge.internal.IndexingQueue.ClaimedJob;
import com.vernudesk.knowledge.internal.TextChunker.ChunkDraft;
import com.vernudesk.knowledge.internal.TextChunker.Section;
import com.vernudesk.organizations.BackgroundOrganizationContext;
import com.vernudesk.organizations.OrganizationNotFoundException;
import com.vernudesk.storage.ObjectStorage;

/**
 * Indexes the documents waiting in the queue (ADR-0010, VD-046, VD-S3-04, VD-S3-05): extracts
 * their text, splits it into chunks, computes a vector for each chunk and stores both. Each job
 * runs in three steps, so no database transaction stays open while a file is parsed or the
 * embedding provider answers:
 * <ol>
 * <li>a short transaction, with the job's organization bound, marks the document
 * {@code PROCESSING} and reads its source;</li>
 * <li>outside any transaction, the PDF is read from storage, its text extracted and split, and
 * the chunks embedded (ADR-0011, VD-047);</li>
 * <li>a short transaction, with the organization bound again, replaces the chunks and their
 * vectors and marks the document {@code INDEXED}, only if it is still processing the same
 * generation.</li>
 * </ol>
 *
 * <p>Without an embedding model (no API key), nothing is claimed: the jobs wait, without spending
 * attempts, until one is configured. A problem with the content fails the document at once
 * ({@link IndexingFailure}). Any other error, the exhausted free quota included, is retried after
 * 1, 5 and 30 minutes; after the fourth attempt the document fails. A job whose run died is claimed
 * again when its lease ends. Logs name jobs and documents by id only, never their content.
 */
@Component
class DocumentIndexer {

	/** The first attempt and three retries. */
	static final int MAX_ATTEMPTS = 4;
	static final List<Duration> RETRY_DELAYS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
			Duration.ofMinutes(30));
	static final int BATCH_SIZE = 5;

	private static final Logger log = LoggerFactory.getLogger(DocumentIndexer.class);

	private final IndexingQueue queue;
	private final BackgroundOrganizationContext organizationContext;
	private final KnowledgeDocumentRepository documents;
	private final DocumentChunkRepository chunks;
	private final ObjectStorage storage;
	private final PdfTextExtractor extractor;
	private final ChunkEmbedder embedder;
	private final ChunkEmbeddingStore embeddings;
	private final TransactionTemplate transactions;
	private final Clock clock;
	private final AtomicBoolean warnedWithoutModel = new AtomicBoolean();

	DocumentIndexer(IndexingQueue queue, BackgroundOrganizationContext organizationContext,
			KnowledgeDocumentRepository documents, DocumentChunkRepository chunks, ObjectStorage storage,
			PdfTextExtractor extractor, ChunkEmbedder embedder, ChunkEmbeddingStore embeddings,
			TransactionTemplate transactions) {
		this.queue = queue;
		this.organizationContext = organizationContext;
		this.documents = documents;
		this.chunks = chunks;
		this.storage = storage;
		this.extractor = extractor;
		this.embedder = embedder;
		this.embeddings = embeddings;
		this.transactions = transactions;
		this.clock = Clock.systemUTC();
	}

	/** Claims and processes one batch of due jobs; returns how many it claimed. */
	int runOnce() {
		if (!embedder.isAvailable()) {
			if (warnedWithoutModel.compareAndSet(false, true)) {
				log.warn("No embedding model is configured ({} is empty): documents stay queued until one is",
						EmbeddingModelConfiguration.API_KEY_PROPERTY);
			}
			return 0;
		}
		var jobs = queue.claim(BATCH_SIZE);
		jobs.forEach(this::process);
		return jobs.size();
	}

	private void process(ClaimedJob job) {
		Source source;
		try {
			source = transactions.execute(transaction -> start(job));
		}
		catch (OrganizationNotFoundException ex) {
			// The organization is gone or no longer active: nothing of it may be processed.
			log.info("Dropping indexing job {}: its organization is not active", job.id());
			queue.complete(job);
			return;
		}
		catch (RuntimeException ex) {
			retryOrFail(job, ex);
			return;
		}
		if (source == null) {
			return;
		}
		List<ChunkDraft> drafts;
		List<float[]> vectors;
		try {
			drafts = TextChunker.chunk(sectionsOf(source));
			vectors = embedder.embed(drafts.stream().map(ChunkDraft::content).toList());
		}
		catch (IndexingFailure failure) {
			fail(job, failure.reason());
			return;
		}
		catch (RuntimeException ex) {
			retryOrFail(job, ex);
			return;
		}
		try {
			transactions.executeWithoutResult(transaction -> finish(job, drafts, vectors));
		}
		catch (RuntimeException ex) {
			retryOrFail(job, ex);
		}
	}

	/** Step 1: the source of the document, or null if there is nothing to do. */
	private Source start(ClaimedJob job) {
		organizationContext.bind(job.organizationId());
		var found = documents.findForUpdateByOrganizationIdAndId(job.organizationId(), job.documentId());
		if (found.isEmpty()) {
			queue.complete(job);
			return null;
		}
		var document = found.get();
		if (document.getIndexingGeneration() != job.generation()) {
			return null; // queued again with a newer generation, which its own job will process
		}
		var status = document.getIndexingStatus();
		if (status == IndexingStatus.INDEXED || status == IndexingStatus.FAILED) {
			queue.complete(job);
			return null;
		}
		document.startIndexing();
		if (job.attempts() > MAX_ATTEMPTS) {
			// Earlier runs died without a result: stop trying.
			document.failIndexing(IndexingFailure.exhausted(MAX_ATTEMPTS).reason());
			queue.complete(job);
			return null;
		}
		return new Source(document.getType(), document.getStorageKey(), document.getBody());
	}

	/** Step 2: the text to split, outside any transaction. */
	private List<Section> sectionsOf(Source source) {
		if (source.type() == DocumentType.ARTICLE) {
			var text = TextChunker.normalize(source.body());
			return text.isEmpty() ? List.of() : List.of(new Section(null, text));
		}
		byte[] content;
		try (var in = storage.open(source.storageKey())) {
			content = in.readAllBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		return extractor.extract(content);
	}

	/** Step 3: stores the chunks and their vectors, only if the document still waits for this generation. */
	private void finish(ClaimedJob job, List<ChunkDraft> drafts, List<float[]> vectors) {
		organizationContext.bind(job.organizationId());
		var found = documents.findForUpdateByOrganizationIdAndId(job.organizationId(), job.documentId());
		if (found.isEmpty()) {
			return; // deleted meanwhile, with its job
		}
		var document = found.get();
		if (!document.isIndexing(job.generation())) {
			if (document.getIndexingGeneration() == job.generation()) {
				queue.complete(job);
			}
			return;
		}
		// Deleting the old chunks also deletes their vectors (ON DELETE CASCADE).
		chunks.deleteByOrganizationIdAndDocumentId(job.organizationId(), job.documentId());
		chunks.flush(); // Hibernate would otherwise insert the new chunks before deleting the old ones
		var chunkVectors = new ArrayList<ChunkVector>(drafts.size());
		for (int i = 0; i < drafts.size(); i++) {
			var draft = drafts.get(i);
			var chunk = chunks.save(document.chunk(draft.index(), draft.content(), draft.page()));
			chunkVectors.add(new ChunkVector(chunk.getId(), vectors.get(i)));
		}
		chunks.flush(); // the vectors reference the chunks, which must be in the database first
		embeddings.insert(job.organizationId(), embedder.modelName(), chunkVectors);
		document.finishIndexing(clock.instant());
		queue.complete(job);
	}

	private void fail(ClaimedJob job, String reason) {
		try {
			transactions.executeWithoutResult(transaction -> {
				organizationContext.bind(job.organizationId());
				documents.findForUpdateByOrganizationIdAndId(job.organizationId(), job.documentId())
					.filter(document -> document.getIndexingGeneration() == job.generation())
					.ifPresent(document -> {
						if (document.getIndexingStatus() == IndexingStatus.PENDING) {
							document.startIndexing(); // step 1 never got through
						}
						if (document.isIndexing(job.generation())) {
							document.failIndexing(reason);
						}
						queue.complete(job);
					});
			});
			log.info("Indexing of document {} failed: {}", job.documentId(), reason);
		}
		catch (RuntimeException ex) {
			// The lease will end and the job will be claimed again.
			log.warn("Could not record the failure of indexing job {}", job.id(), ex);
		}
	}

	private void retryOrFail(ClaimedJob job, RuntimeException cause) {
		if (job.attempts() >= MAX_ATTEMPTS) {
			log.warn("Indexing job {} failed on its last attempt", job.id(), cause);
			fail(job, IndexingFailure.exhausted(MAX_ATTEMPTS).reason());
			return;
		}
		var delay = RETRY_DELAYS.get(job.attempts() - 1);
		log.warn("Indexing job {} failed on attempt {}; retrying in {}", job.id(), job.attempts(), delay, cause);
		try {
			queue.retryLater(job, delay);
		}
		catch (RuntimeException ex) {
			log.warn("Could not reschedule indexing job {}", job.id(), ex);
		}
	}

	private record Source(DocumentType type, String storageKey, String body) {
	}
}
