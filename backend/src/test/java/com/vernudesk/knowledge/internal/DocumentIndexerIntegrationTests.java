package com.vernudesk.knowledge.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;
import com.vernudesk.storage.ObjectStorage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/**
 * The background indexer against PostgreSQL (VD-S3-04, ADR-0010): articles and PDF files become
 * chunks, problems with the file fail at once, other errors are retried, a change of content
 * discards a run in progress, and every job works inside its own organization.
 */
@SpringBootTest
class DocumentIndexerIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private DocumentIndexer indexer;

	@Autowired
	private IndexingQueue queue;

	@Autowired
	private KnowledgeDocumentRepository documents;

	@Autowired
	private DocumentChunkRepository chunks;

	@Autowired
	private ObjectStorage storage;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@MockitoSpyBean
	private PdfTextExtractor extractor;

	@BeforeEach
	void emptyTheQueue() {
		// Jobs left by other test classes would be claimed here too.
		jdbcTemplate.update("DELETE FROM knowledge.indexing_jobs");
	}

	// --- Indexing ------------------------------------------------------------------------------

	@Test
	void anArticleIsSplitIntoChunksAndMarkedIndexed() {
		var alpha = createOrganization();
		var id = queueArticle(alpha, "Reset a password", "Open Settings.\n\nThen choose Security.");

		assertEquals(1, indexer.runOnce());

		var document = read(alpha, id);
		assertEquals(IndexingStatus.INDEXED, document.getIndexingStatus());
		assertNotNull(document.getIndexedAt());
		var stored = chunksOf(alpha, id);
		assertEquals(1, stored.size());
		assertEquals("Open Settings.\n\nThen choose Security.", stored.get(0).getContent());
		assertNull(stored.get(0).getPageNumber());
		assertEquals(0, jobsFor(id), "a finished job is removed");
	}

	@Test
	void aPdfIsExtractedPageByPage() {
		var alpha = createOrganization();
		var id = queuePdf(alpha, TestPdfs.withPages("Billing guide", "", "Invoices are sent monthly"));

		indexer.runOnce();

		assertEquals(IndexingStatus.INDEXED, read(alpha, id).getIndexingStatus());
		var stored = chunksOf(alpha, id);
		assertEquals(2, stored.size());
		assertEquals("Billing guide", stored.get(0).getContent());
		assertEquals(1, stored.get(0).getPageNumber());
		assertEquals("Invoices are sent monthly", stored.get(1).getContent());
		assertEquals(3, stored.get(1).getPageNumber());
	}

	@Test
	void indexingAgainReplacesTheOldChunks() {
		var alpha = createOrganization();
		var id = queueArticle(alpha, "Guide", "Short text.");
		indexer.runOnce();

		inOrganization(alpha, () -> {
			var document = documents.findById(id).orElseThrow();
			document.editArticle("Guide", "word ".repeat(600).strip());
			documents.saveAndFlush(document);
			queue.schedule(alpha, id, document.getIndexingGeneration());
			return null;
		});
		indexer.runOnce();

		var stored = chunksOf(alpha, id);
		assertTrue(stored.size() > 1);
		assertEquals(0, stored.get(0).getChunkIndex());
		assertTrue(stored.stream().noneMatch(chunk -> chunk.getContent().equals("Short text.")));
		assertEquals(IndexingStatus.INDEXED, read(alpha, id).getIndexingStatus());
	}

	@Test
	void eachJobWritesOnlyInItsOwnOrganization() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaDocument = queueArticle(alpha, "Alpha", "Alpha text.");
		var betaDocument = queueArticle(beta, "Beta", "Beta text.");

		assertEquals(2, indexer.runOnce());

		assertEquals("Alpha text.", chunksOf(alpha, alphaDocument).get(0).getContent());
		assertEquals("Beta text.", chunksOf(beta, betaDocument).get(0).getContent());
		assertTrue(chunksOf(beta, alphaDocument).isEmpty());
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM knowledge.knowledge_chunks WHERE organization_id = ?", Integer.class, alpha)));
	}

	// --- Failures ------------------------------------------------------------------------------

	@Test
	void aProblemWithTheFileFailsAtOnceWithoutRetrying() {
		var alpha = createOrganization();
		var id = queuePdf(alpha, TestPdfs.encrypted("Secret"));

		indexer.runOnce();

		var document = read(alpha, id);
		assertEquals(IndexingStatus.FAILED, document.getIndexingStatus());
		assertEquals("The PDF is encrypted.", document.getIndexingError());
		assertEquals(0, jobsFor(id), "a permanent failure is not retried");
		assertTrue(chunksOf(alpha, id).isEmpty());
	}

	@Test
	void otherErrorsAreRetriedThreeTimesWithGrowingDelaysThenFail() {
		var alpha = createOrganization();
		// A key that was never written: reading the file fails, which may be temporary.
		var id = queueDocument(alpha, KnowledgeDocument.pdf(alpha, createAdmin(alpha), "Lost file",
				new StoredPdf(storage.newKey(alpha), "lost.pdf", 10, new byte[32]), DocumentVisibility.INTERNAL));

		for (var delay : DocumentIndexer.RETRY_DELAYS) {
			var before = Instant.now();
			assertEquals(1, indexer.runOnce());
			var job = jobOf(id);
			assertNull(job.get("locked_until"), "released until the retry");
			var due = ((java.sql.Timestamp) job.get("available_at")).toInstant();
			assertTrue(!due.isBefore(before.plus(delay).minusSeconds(5)) && due.isBefore(Instant.now().plus(delay)),
					"retried after " + delay);
			assertEquals(IndexingStatus.PROCESSING, read(alpha, id).getIndexingStatus());
			assertEquals(0, indexer.runOnce(), "not due yet");
			makeDue(id);
		}
		indexer.runOnce();

		var document = read(alpha, id);
		assertEquals(IndexingStatus.FAILED, document.getIndexingStatus());
		assertEquals("Indexing failed after 4 attempts.", document.getIndexingError());
		assertEquals(0, jobsFor(id));
	}

	// --- Concurrency and recovery --------------------------------------------------------------

	@Test
	void aChangeOfContentDuringExtractionDiscardsTheOldResult() {
		var alpha = createOrganization();
		var id = queuePdf(alpha, TestPdfs.withPages("Old content"));
		var changed = new AtomicBoolean();
		doAnswer(invocation -> {
			if (changed.compareAndSet(false, true)) {
				// Meanwhile, an administrator replaces the content and a newer run starts.
				inOrganization(alpha, () -> {
					var document = documents.findById(id).orElseThrow();
					document.retitle("New title");
					document.startIndexing();
					documents.saveAndFlush(document);
					queue.schedule(alpha, id, document.getIndexingGeneration());
					return null;
				});
			}
			return invocation.callRealMethod();
		}).when(extractor).extract(any());

		indexer.runOnce();

		var document = read(alpha, id);
		assertEquals(IndexingStatus.PROCESSING, document.getIndexingStatus(), "the newer run is still going");
		assertEquals(1, document.getIndexingGeneration());
		assertTrue(chunksOf(alpha, id).isEmpty(), "the old run stored nothing");
		assertEquals(1, jobsFor(id), "the newer generation is still queued");

		indexer.runOnce();
		assertEquals(IndexingStatus.INDEXED, read(alpha, id).getIndexingStatus());
		assertEquals(1, chunksOf(alpha, id).size());
	}

	@Test
	void aJobWhoseRunDiedIsClaimedAgainWhenItsLeaseEnds() {
		var alpha = createOrganization();
		var id = queueArticle(alpha, "Guide", "Text.");
		inOrganization(alpha, () -> {
			queue.claim(5); // a run that claims the job and then dies
			var document = documents.findById(id).orElseThrow();
			document.startIndexing();
			return documents.saveAndFlush(document);
		});

		assertEquals(0, indexer.runOnce(), "the lease is still running");
		jdbcTemplate.update("UPDATE knowledge.indexing_jobs SET locked_until = now() - interval '1 second' "
				+ "WHERE document_id = ?", id);
		assertEquals(1, indexer.runOnce());

		assertEquals(IndexingStatus.INDEXED, read(alpha, id).getIndexingStatus());
	}

	@Test
	void runsThatKeepDyingStopAfterTheLastAttempt() {
		var alpha = createOrganization();
		var id = queueArticle(alpha, "Guide", "Text.");
		jdbcTemplate.update("UPDATE knowledge.indexing_jobs SET attempts = ? WHERE document_id = ?",
				DocumentIndexer.MAX_ATTEMPTS, id);

		indexer.runOnce();

		assertEquals(IndexingStatus.FAILED, read(alpha, id).getIndexingStatus());
		assertEquals("Indexing failed after 4 attempts.", read(alpha, id).getIndexingError());
	}

	@Test
	void concurrentRunsSkipTheJobsAnotherOneIsClaiming() throws Exception {
		var alpha = createOrganization();
		queueArticle(alpha, "Guide", "Text.");
		var claimed = new CountDownLatch(1);
		var release = new CountDownLatch(1);

		var holder = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(transaction -> {
			assertEquals(1, queue.claim(5).size());
			claimed.countDown();
			await(release);
		}));
		try {
			await(claimed);
			var started = System.nanoTime();
			assertTrue(queue.claim(5).isEmpty(), "the locked job is skipped");
			assertTrue(Duration.ofNanos(System.nanoTime() - started).toSeconds() < 5, "without waiting for the lock");
		}
		finally {
			release.countDown();
			holder.get(10, TimeUnit.SECONDS);
		}
	}

	@Test
	void jobsOfAnInactiveOrganizationAreDropped() {
		var alpha = createOrganization();
		var id = queueArticle(alpha, "Guide", "Text.");
		inOrganization(alpha, () -> jdbcTemplate.update(
				"UPDATE organizations.organizations SET status = 'SUSPENDED' WHERE id = ?", alpha));

		indexer.runOnce();

		assertEquals(0, jobsFor(id));
		assertEquals(IndexingStatus.PENDING, read(alpha, id).getIndexingStatus(), "nothing of it was processed");
		assertTrue(chunksOf(alpha, id).isEmpty());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private UUID queueArticle(UUID organizationId, String title, String body) {
		return queueDocument(organizationId,
				KnowledgeDocument.article(organizationId, createAdmin(organizationId), title, body,
						DocumentVisibility.INTERNAL));
	}

	private UUID queuePdf(UUID organizationId, byte[] content) {
		var key = storage.newKey(organizationId);
		storage.put(key, content);
		var upload = PdfUpload.of("guide.pdf", content);
		return queueDocument(organizationId, KnowledgeDocument.pdf(organizationId, createAdmin(organizationId), "Guide",
				upload.storedAs(key), DocumentVisibility.INTERNAL));
	}

	/** As {@code KnowledgeDocuments} does: the document and its job in one transaction. */
	private UUID queueDocument(UUID organizationId, KnowledgeDocument document) {
		return inOrganization(organizationId, () -> {
			var saved = documents.saveAndFlush(document);
			queue.schedule(organizationId, saved.getId(), saved.getIndexingGeneration());
			return saved.getId();
		});
	}

	private KnowledgeDocument read(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> documents.findById(documentId).orElseThrow());
	}

	private java.util.List<DocumentChunk> chunksOf(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId,
				() -> chunks.findByOrganizationIdAndDocumentIdOrderByChunkIndex(organizationId, documentId));
	}

	private int jobsFor(UUID documentId) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM knowledge.indexing_jobs WHERE document_id = ?",
				Integer.class, documentId);
	}

	private Map<String, Object> jobOf(UUID documentId) {
		return jdbcTemplate.queryForMap("SELECT * FROM knowledge.indexing_jobs WHERE document_id = ?", documentId);
	}

	private void makeDue(UUID documentId) {
		jdbcTemplate.update("UPDATE knowledge.indexing_jobs SET available_at = now() WHERE document_id = ?",
				documentId);
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(10, TimeUnit.SECONDS)) {
				throw new IllegalStateException("timed out waiting for the other transaction");
			}
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(ex);
		}
	}

	private UUID createOrganization() {
		return transactionTemplate.execute(transaction -> {
			var id = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
			bind(id);
			jdbcTemplate.update("INSERT INTO organizations.organizations (id, slug, name, status) VALUES (?, ?, ?, 'ACTIVE')",
					id, "org-" + UUID.randomUUID(), "Organization");
			return id;
		});
	}

	private UUID createAdmin(UUID organizationId) {
		var userId = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				"member-" + UUID.randomUUID() + "@example.com", "Member");
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, 'ADMIN') RETURNING id""", UUID.class, organizationId, userId));
	}

	private <T> T inOrganization(UUID organizationId, Supplier<T> work) {
		return transactionTemplate.execute(transaction -> {
			bind(organizationId);
			return work.get();
		});
	}

	/** Same transaction-local setting as {@code OrganizationDatabaseContext}, which is internal to its module. */
	private void bind(UUID organizationId) {
		jdbcTemplate.queryForObject("SELECT set_config('app.current_organization_id', ?, true)", String.class,
				organizationId.toString());
	}
}
