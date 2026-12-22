package com.vernudesk.knowledge.internal;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The scheduled run of the indexer (ADR-0010), switched on only here, with the fake embedding
 * model (ADR-0011). The context is closed after the class, so its scheduler never touches the data
 * of other test classes.
 */
@SpringBootTest
@Import(FakeEmbeddingModel.Configuration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class IndexingSchedulerIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
		registry.add("vernudesk.knowledge.indexing.scheduler-enabled", () -> "true");
		registry.add("vernudesk.knowledge.indexing.poll-interval", () -> "PT0.2S");
	}

	@Autowired
	private KnowledgeDocumentRepository documents;

	@Autowired
	private IndexingQueue queue;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Test
	void aQueuedDocumentIsIndexedInTheBackground() throws Exception {
		var alpha = createOrganization();
		var admin = createAdmin(alpha);
		var id = inOrganization(alpha, () -> {
			var document = documents.saveAndFlush(KnowledgeDocument.article(alpha, admin, "Guide",
					"Indexed without anyone asking.", DocumentVisibility.INTERNAL));
			queue.schedule(alpha, document.getId(), document.getIndexingGeneration());
			return document.getId();
		});

		var deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
		var status = IndexingStatus.PENDING;
		while (status != IndexingStatus.INDEXED && System.nanoTime() < deadline) {
			Thread.sleep(100);
			status = inOrganization(alpha, () -> documents.findById(id).orElseThrow().getIndexingStatus());
		}

		assertEquals(IndexingStatus.INDEXED, status);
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

	private void bind(UUID organizationId) {
		jdbcTemplate.queryForObject("SELECT set_config('app.current_organization_id', ?, true)", String.class,
				organizationId.toString());
	}
}
