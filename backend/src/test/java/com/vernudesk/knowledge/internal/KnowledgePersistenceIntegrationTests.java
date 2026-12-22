package com.vernudesk.knowledge.internal;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JPA mapping of {@link KnowledgeDocument} and {@link DocumentChunk} under row-level security
 * (VD-S3-01): the repositories only see the organization bound to the transaction.
 */
@SpringBootTest
class KnowledgePersistenceIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private KnowledgeDocumentRepository documents;

	@Autowired
	private DocumentChunkRepository chunks;

	@Test
	void savesAnArticleWithItsDefaultsAndReadsItBack() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");

		var id = inOrganization(alpha, () -> documents.saveAndFlush(KnowledgeDocument.article(alpha, admin,
				"Reset a password", "Use the link on the sign-in page.", DocumentVisibility.SHARED_WITH_CUSTOMERS)).getId());

		var saved = inOrganization(alpha, () -> documents.findByOrganizationIdAndId(alpha, id).orElseThrow());
		assertEquals(7, saved.getId().version());
		assertEquals(DocumentType.ARTICLE, saved.getType());
		assertEquals("Use the link on the sign-in page.", saved.getBody());
		assertEquals(DocumentVisibility.SHARED_WITH_CUSTOMERS, saved.getVisibility());
		assertEquals(PublicationStatus.DRAFT, saved.getPublicationStatus());
		assertEquals(IndexingStatus.PENDING, saved.getIndexingStatus());
		assertEquals(admin, saved.getCreatedByMembershipId());
		assertNotNull(saved.getCreatedAt());
		assertNotNull(saved.getUpdatedAt());
	}

	@Test
	void savesAPdfWithItsFileReference() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");
		var hash = new byte[32];
		hash[31] = 9;
		var file = new StoredPdf(alpha + "/" + newId(), "billing.pdf", 4096, hash);

		var id = inOrganization(alpha, () -> documents.saveAndFlush(
				KnowledgeDocument.pdf(alpha, admin, "Billing guide", file, DocumentVisibility.INTERNAL)).getId());

		var saved = inOrganization(alpha, () -> documents.findByOrganizationIdAndId(alpha, id).orElseThrow());
		assertEquals(DocumentType.PDF, saved.getType());
		assertNull(saved.getBody());
		assertEquals(file.storageKey(), saved.getStorageKey());
		assertEquals("billing.pdf", saved.getOriginalFilename());
		assertEquals("application/pdf", saved.getContentType());
		assertEquals(4096L, saved.getSizeBytes());
		assertArrayEquals(hash, saved.getSha256());
	}

	@Test
	void anIndexingRunStoresChunksInOrderAndRecordsTheResult() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");
		var id = inOrganization(alpha, () -> documents.saveAndFlush(KnowledgeDocument.article(alpha, admin,
				"Reset a password", "First part. Second part.", DocumentVisibility.INTERNAL)).getId());
		var finishedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

		inOrganization(alpha, () -> {
			var document = documents.findByOrganizationIdAndId(alpha, id).orElseThrow();
			document.startIndexing();
			chunks.save(document.chunk(1, "Second part.", null));
			chunks.save(document.chunk(0, "First part.", null));
			document.finishIndexing(finishedAt);
			return null;
		});

		var stored = inOrganization(alpha, () -> chunks.findByOrganizationIdAndDocumentIdOrderByChunkIndex(alpha, id));
		assertEquals(2, stored.size());
		assertEquals("First part.", stored.get(0).getContent());
		assertEquals(1, stored.get(1).getChunkIndex());
		assertEquals(7, stored.get(0).getId().version());
		var indexed = inOrganization(alpha, () -> documents.findByOrganizationIdAndId(alpha, id).orElseThrow());
		assertEquals(IndexingStatus.INDEXED, indexed.getIndexingStatus());
		assertEquals(finishedAt, indexed.getIndexedAt());

		assertEquals(2L, inOrganization(alpha, () -> chunks.deleteByOrganizationIdAndDocumentId(alpha, id)),
				"reindexing starts by removing the old chunks");
	}

	@Test
	void aFailedRunKeepsItsReason() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");
		var file = new StoredPdf(alpha + "/" + newId(), "scan.pdf", 10, new byte[32]);
		var id = inOrganization(alpha, () -> documents.saveAndFlush(
				KnowledgeDocument.pdf(alpha, admin, "Scanned contract", file, DocumentVisibility.INTERNAL)).getId());

		inOrganization(alpha, () -> {
			var document = documents.findByOrganizationIdAndId(alpha, id).orElseThrow();
			document.startIndexing();
			document.failIndexing("The PDF has no text layer.");
			return null;
		});

		var failed = inOrganization(alpha, () -> documents.findByOrganizationIdAndId(alpha, id).orElseThrow());
		assertEquals(IndexingStatus.FAILED, failed.getIndexingStatus());
		assertEquals("The PDF has no text layer.", failed.getIndexingError());
	}

	@Test
	void deletingADocumentDeletesItsChunks() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");
		var id = inOrganization(alpha, () -> {
			var document = documents.saveAndFlush(KnowledgeDocument.article(alpha, admin, "Old article", "Old text.",
					DocumentVisibility.INTERNAL));
			document.startIndexing();
			chunks.saveAndFlush(document.chunk(0, "Old text.", null));
			return document.getId();
		});

		inOrganization(alpha, () -> {
			documents.delete(documents.findByOrganizationIdAndId(alpha, id).orElseThrow());
			return null;
		});

		assertTrue(inOrganization(alpha, () -> chunks.findByOrganizationIdAndDocumentIdOrderByChunkIndex(alpha, id))
				.isEmpty());
	}

	@Test
	void repositoriesOnlySeeTheBoundOrganization() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var admin = createMembership(alpha, "ADMIN");
		var id = inOrganization(alpha, () -> {
			var document = documents.saveAndFlush(KnowledgeDocument.article(alpha, admin, "Alpha only",
					"Private to Alpha.", DocumentVisibility.SHARED_WITH_CUSTOMERS));
			document.startIndexing();
			chunks.saveAndFlush(document.chunk(0, "Private to Alpha.", null));
			return document.getId();
		});

		assertTrue(inOrganization(beta, () -> documents.findById(id)).isEmpty());
		assertTrue(inOrganization(beta, () -> documents.findByOrganizationIdOrderByUpdatedAtDesc(alpha)).isEmpty(),
				"even asking for Alpha's id explicitly, Beta's context returns nothing");
		assertTrue(inOrganization(beta, () -> chunks.findByOrganizationIdAndDocumentIdOrderByChunkIndex(alpha, id))
				.isEmpty());
		assertEquals(0L, inOrganization(beta, () -> chunks.deleteByOrganizationIdAndDocumentId(alpha, id)));
		assertEquals(1, inOrganization(alpha, () -> documents.findByOrganizationIdOrderByUpdatedAtDesc(alpha)).size());
		assertEquals(1, inOrganization(alpha, () -> chunks.findByOrganizationIdAndDocumentIdOrderByChunkIndex(alpha, id))
				.size());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private UUID newId() {
		return jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
	}

	private UUID createOrganization() {
		return transactionTemplate.execute(transaction -> {
			var id = newId();
			bind(id);
			jdbcTemplate.update("INSERT INTO organizations.organizations (id, slug, name, status) VALUES (?, ?, ?, 'ACTIVE')",
					id, "org-" + UUID.randomUUID(), "Organization");
			return id;
		});
	}

	private UUID createMembership(UUID organizationId, String role) {
		var userId = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				"member-" + UUID.randomUUID() + "@example.com", "Member");
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, ?) RETURNING id""", UUID.class, organizationId, userId, role));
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
