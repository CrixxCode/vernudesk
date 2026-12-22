package com.vernudesk.knowledge.internal;

import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Schema of {@code V8__knowledge.sql} (VD-S3-01), exercised with the application role: what an
 * article and a PDF must carry, the indexing status, composite foreign keys that keep chunks and
 * creators inside one organization, and row-level security on documents and chunks.
 */
@SpringBootTest
class KnowledgeSchemaIntegrationTests {

	private static final String SHA256 = "decode(repeat('ab', 32), 'hex')";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	// --- Defaults and constraints --------------------------------------------------------------

	@Test
	void aNewDocumentIsAnInternalDraftWaitingToBeIndexed() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");

		var document = insertArticle(alpha, admin);

		var row = inOrganization(alpha, () -> jdbcTemplate.queryForMap("""
				SELECT visibility, publication_status, indexing_status, indexing_error, indexed_at
				FROM knowledge.knowledge_documents WHERE id = ?""", document));
		assertEquals("INTERNAL", row.get("visibility"));
		assertEquals("DRAFT", row.get("publication_status"));
		assertEquals("PENDING", row.get("indexing_status"));
		assertNull(row.get("indexing_error"));
		assertNull(row.get("indexed_at"));
		assertEquals(7, document.version());
	}

	@Test
	void typeTitleVisibilityAndPublicationAreValidated() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");

		// The source check, also limited to ARTICLE and PDF, is evaluated first: PostgreSQL checks by name.
		expectViolation(alpha, "ck_knowledge_documents_source", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body)
				VALUES (?, ?, 'VIDEO', 'Title', 'Text')""", alpha, admin);
		expectViolation(alpha, "ck_knowledge_documents_title", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body)
				VALUES (?, ?, 'ARTICLE', '  ', 'Text')""", alpha, admin);
		expectViolation(alpha, "ck_knowledge_documents_visibility", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body, visibility)
				VALUES (?, ?, 'ARTICLE', 'Title', 'Text', 'TEAM_RESTRICTED')""", alpha, admin);
		expectViolation(alpha, "ck_knowledge_documents_publication", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body, publication_status)
				VALUES (?, ?, 'ARTICLE', 'Title', 'Text', 'ARCHIVED')""", alpha, admin);
	}

	@Test
	void anArticleHasATextAndNoFile() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");

		expectViolation(alpha, "ck_knowledge_documents_source", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title)
				VALUES (?, ?, 'ARTICLE', 'Title')""", alpha, admin);
		expectViolation(alpha, "ck_knowledge_documents_source", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body)
				VALUES (?, ?, 'ARTICLE', 'Title', '   ')""", alpha, admin);
		expectViolation(alpha, "ck_knowledge_documents_source", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body)
				VALUES (?, ?, 'ARTICLE', 'Title', repeat('x', 100001))""", alpha, admin);
		expectViolation(alpha, "ck_knowledge_documents_source", """
				INSERT INTO knowledge.knowledge_documents
				    (organization_id, created_by_membership_id, document_type, title, body,
				     storage_key, original_filename, content_type, size_bytes, sha256)
				VALUES (?, ?, 'ARTICLE', 'Title', 'Text', ?, 'guide.pdf', 'application/pdf', 10, %s)""".formatted(SHA256),
				alpha, admin, storageKey(alpha));
	}

	@Test
	void aPdfHasACompleteFileAndNoTextOfItsOwn() {
		var alpha = createOrganization();
		var admin = createMembership(alpha, "ADMIN");

		insertPdf(alpha, admin, storageKey(alpha));
		expectViolation(alpha, "ck_knowledge_documents_source", pdfSql("'Text'", "'application/pdf'", "10", SHA256),
				alpha, admin, storageKey(alpha));
		expectViolation(alpha, "ck_knowledge_documents_source", pdfSql("NULL", "'text/html'", "10", SHA256),
				alpha, admin, storageKey(alpha));
		expectViolation(alpha, "ck_knowledge_documents_source", pdfSql("NULL", "'application/pdf'", "0", SHA256),
				alpha, admin, storageKey(alpha));
		expectViolation(alpha, "ck_knowledge_documents_source",
				pdfSql("NULL", "'application/pdf'", "10", "decode('abcd', 'hex')"), alpha, admin, storageKey(alpha));
		expectViolation(alpha, "ck_knowledge_documents_source", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title)
				VALUES (?, ?, 'PDF', 'Guide')""", alpha, admin);
	}

	@Test
	void theFileLivesUnderItsOrganizationsPrefixWithAnUnguessableName() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var admin = createMembership(alpha, "ADMIN");
		var key = storageKey(alpha);
		insertPdf(alpha, admin, key);

		expectViolation(alpha, "ck_knowledge_documents_storage_key", pdfSql(), alpha, admin, storageKey(beta));
		expectViolation(alpha, "ck_knowledge_documents_storage_key", pdfSql(), alpha, admin, alpha + "/guide.pdf");
		expectViolation(alpha, "ck_knowledge_documents_storage_key", pdfSql(), alpha, admin,
				alpha + "/" + UUID.randomUUID());
		expectViolation(alpha, "uq_knowledge_documents_storage_key", pdfSql(), alpha, admin, key);
	}

	@Test
	void onlyAFailureHasAnErrorAndOnlyAnIndexedDocumentHasADate() {
		var alpha = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));

		expectViolation(alpha, "ck_knowledge_documents_indexing",
				"UPDATE knowledge.knowledge_documents SET indexing_status = 'QUEUED' WHERE id = ?", document);
		expectViolation(alpha, "ck_knowledge_documents_indexing_error",
				"UPDATE knowledge.knowledge_documents SET indexing_status = 'FAILED' WHERE id = ?", document);
		expectViolation(alpha, "ck_knowledge_documents_indexing_error",
				"UPDATE knowledge.knowledge_documents SET indexing_status = 'FAILED', indexing_error = ' ' WHERE id = ?",
				document);
		expectViolation(alpha, "ck_knowledge_documents_indexing_error",
				"UPDATE knowledge.knowledge_documents SET indexing_error = 'Stale' WHERE id = ?", document);
		expectViolation(alpha, "ck_knowledge_documents_indexed_at",
				"UPDATE knowledge.knowledge_documents SET indexing_status = 'INDEXED' WHERE id = ?", document);
		expectViolation(alpha, "ck_knowledge_documents_indexed_at",
				"UPDATE knowledge.knowledge_documents SET indexed_at = now() WHERE id = ?", document);

		assertEquals(1, inOrganization(alpha, () -> jdbcTemplate.update(
				"UPDATE knowledge.knowledge_documents SET indexing_status = 'INDEXED', indexed_at = now() WHERE id = ?",
				document)));
		assertEquals(1, inOrganization(alpha, () -> jdbcTemplate.update("""
				UPDATE knowledge.knowledge_documents
				SET indexing_status = 'FAILED', indexed_at = NULL, indexing_error = 'No text layer' WHERE id = ?""",
				document)));
	}

	@Test
	void chunksAreNumberedOncePerDocumentAndHoldBoundedText() {
		var alpha = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));
		insertChunk(alpha, alpha, document, 0);

		expectViolation(alpha, "uq_knowledge_chunks_position", chunkSql("0", "'Text'", "NULL"), alpha, document);
		expectViolation(alpha, "ck_knowledge_chunks_index", chunkSql("-1", "'Text'", "NULL"), alpha, document);
		expectViolation(alpha, "ck_knowledge_chunks_content", chunkSql("1", "'  '", "NULL"), alpha, document);
		expectViolation(alpha, "ck_knowledge_chunks_content", chunkSql("1", "repeat('x', 20001)", "NULL"), alpha,
				document);
		expectViolation(alpha, "ck_knowledge_chunks_page", chunkSql("1", "'Text'", "0"), alpha, document);
		inOrganization(alpha, () -> jdbcTemplate.update(chunkSql("1", "'Page one'", "1"), alpha, document));
	}

	// --- References stay inside one organization -----------------------------------------------

	@Test
	void theCreatorMustBelongToTheDocumentsOrganization() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var betaAdmin = createMembership(beta, "ADMIN");

		expectViolation(alpha, "fk_knowledge_documents_creator", """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body)
				VALUES (?, ?, 'ARTICLE', 'Title', 'Text')""", alpha, betaAdmin);
	}

	@Test
	void aChunkCannotPointAtAnotherOrganizationsDocument() {
		var alpha = createOrganization();
		var beta = createOrganization();
		createMembership(alpha, "ADMIN");
		var betaDocument = insertArticle(beta, createMembership(beta, "ADMIN"));

		expectViolation(alpha, "fk_knowledge_chunks_document", chunkSql("0", "'Text'", "NULL"), alpha, betaDocument);
	}

	@Test
	void deletingADocumentRemovesItsChunks() {
		var alpha = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));
		insertChunk(alpha, alpha, document, 0);
		insertChunk(alpha, alpha, document, 1);

		assertEquals(1, inOrganization(alpha,
				() -> jdbcTemplate.update("DELETE FROM knowledge.knowledge_documents WHERE id = ?", document)));

		assertEquals(0, chunksIn(alpha, document));
	}

	// --- Indexing queue (V9, ADR-0010) ---------------------------------------------------------

	@Test
	void theQueueHoldsOnlyIdentifiersAndHasNoRowLevelSecurity() {
		var columns = jdbcTemplate.queryForList("""
				SELECT column_name FROM information_schema.columns
				WHERE table_schema = 'knowledge' AND table_name = 'indexing_jobs' ORDER BY ordinal_position""",
				String.class);
		assertEquals(java.util.List.of("id", "organization_id", "document_id", "generation", "attempts", "available_at",
				"locked_until", "created_at", "updated_at"), columns, "no content and no error messages");
		assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
				"SELECT relrowsecurity FROM pg_class WHERE oid = 'knowledge.indexing_jobs'::regclass", Boolean.class));
	}

	@Test
	void aJobPointsAtADocumentOfItsOwnOrganizationOnceAndGoesWithIt() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));
		var jobSql = "INSERT INTO knowledge.indexing_jobs (organization_id, document_id, generation) VALUES (?, ?, ?)";

		expectViolation(alpha, "fk_indexing_jobs_document", jobSql, beta, document, 0);
		expectViolation(alpha, "ck_indexing_jobs_generation", jobSql, alpha, document, -1);
		inOrganization(alpha, () -> jdbcTemplate.update(jobSql, alpha, document, 0));
		expectViolation(alpha, "uq_indexing_jobs_document", jobSql, alpha, document, 1);
		expectViolation(alpha, "ck_knowledge_documents_generation",
				"UPDATE knowledge.knowledge_documents SET indexing_generation = -1 WHERE id = ?", document);

		inOrganization(alpha, () -> jdbcTemplate.update("DELETE FROM knowledge.knowledge_documents WHERE id = ?",
				document));
		assertEquals(0, jdbcTemplate.queryForObject(
				"SELECT count(*) FROM knowledge.indexing_jobs WHERE document_id = ?", Integer.class, document));
	}

	// --- Chunk embeddings (V10, ADR-0011) ------------------------------------------------------

	@Test
	void vectorsHaveTheModelsSizeAndAnHnswIndexByCosineDistance() {
		assertEquals("vector(768)", jdbcTemplate.queryForObject("""
				SELECT format_type(atttypid, atttypmod) FROM pg_attribute
				WHERE attrelid = 'knowledge.knowledge_chunk_embeddings'::regclass AND attname = 'embedding'""",
				String.class));
		var index = jdbcTemplate.queryForObject(
				"SELECT indexdef FROM pg_indexes WHERE indexname = 'ix_knowledge_chunk_embeddings_hnsw'", String.class);
		assertTrue(index.contains("USING hnsw") && index.contains("vector_cosine_ops"), index);

		var alpha = createOrganization();
		var chunk = insertChunkReturningId(alpha, insertArticle(alpha, createMembership(alpha, "ADMIN")));
		expectViolation(alpha, "expected 768 dimensions", vectorSql(767), chunk, alpha, "gemini-embedding-001");
		expectViolation(alpha, "ck_knowledge_chunk_embeddings_model", vectorSql(768), chunk, alpha, " ");
		insertVector(alpha, chunk);
		expectViolation(alpha, "pk_knowledge_chunk_embeddings", vectorSql(768), chunk, alpha, "gemini-embedding-001");
	}

	@Test
	void aVectorBelongsToAChunkOfItsOwnOrganizationAndGoesWithIt() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));
		var chunk = insertChunkReturningId(alpha, document);
		var betaChunk = insertChunkReturningId(beta, insertArticle(beta, createMembership(beta, "ADMIN")));

		expectViolation(alpha, "fk_knowledge_chunk_embeddings_chunk", vectorSql(768), betaChunk, alpha,
				"gemini-embedding-001");
		insertVector(alpha, chunk);
		assertEquals(1, vectorsIn(alpha, chunk));

		inOrganization(alpha,
				() -> jdbcTemplate.update("DELETE FROM knowledge.knowledge_documents WHERE id = ?", document));
		assertEquals(0, vectorsIn(alpha, chunk), "deleting the document deletes its chunks and their vectors");
	}

	@Test
	void vectorsAreVisibleOnlyInTheirOrganizationsContext() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var chunk = insertChunkReturningId(alpha, insertArticle(alpha, createMembership(alpha, "ADMIN")));
		insertVector(alpha, chunk);

		assertEquals(1, vectorsIn(alpha, chunk));
		assertEquals(0, vectorsIn(beta, chunk));
		assertEquals(0, countWithoutContext(
				"SELECT count(*) FROM knowledge.knowledge_chunk_embeddings WHERE chunk_id = ?", chunk),
				"without a context no vector is visible");
		expectRowSecurityViolation(beta, vectorSql(768), UUID.randomUUID(), alpha, "gemini-embedding-001");
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"DELETE FROM knowledge.knowledge_chunk_embeddings WHERE chunk_id = ?", chunk)));
		assertEquals(1, vectorsIn(alpha, chunk));
	}

	// --- Row-level security with the application role ------------------------------------------

	@Test
	void documentsAndChunksAreVisibleOnlyInTheirOrganizationsContext() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));
		insertChunk(alpha, alpha, document, 0);

		assertEquals(1, countIn(alpha, document));
		assertEquals(1, chunksIn(alpha, document));
		assertEquals(0, countIn(beta, document));
		assertEquals(0, chunksIn(beta, document));
		assertEquals(0, countWithoutContext("SELECT count(*) FROM knowledge.knowledge_documents WHERE id = ?", document),
				"without a context no document is visible");
		assertEquals(0,
				countWithoutContext("SELECT count(*) FROM knowledge.knowledge_chunks WHERE document_id = ?", document),
				"without a context no chunk is visible");
	}

	@Test
	void anotherOrganizationsContextCanNeitherWriteNorChangeItsRows() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var admin = createMembership(alpha, "ADMIN");
		var document = insertArticle(alpha, admin);
		insertChunk(alpha, alpha, document, 0);

		expectRowSecurityViolation(beta, """
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body)
				VALUES (?, ?, 'ARTICLE', 'Title', 'Text')""", alpha, admin);
		expectRowSecurityViolation(beta, chunkSql("1", "'Text'", "NULL"), alpha, document);
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"UPDATE knowledge.knowledge_documents SET visibility = 'SHARED_WITH_CUSTOMERS' WHERE id = ?", document)));
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"UPDATE knowledge.knowledge_chunks SET content = 'Injected' WHERE document_id = ?", document)));
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"DELETE FROM knowledge.knowledge_chunks WHERE document_id = ?", document)));
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"DELETE FROM knowledge.knowledge_documents WHERE id = ?", document)));

		assertEquals("INTERNAL", inOrganization(alpha, () -> jdbcTemplate.queryForObject(
				"SELECT visibility FROM knowledge.knowledge_documents WHERE id = ?", String.class, document)));
		assertEquals(1, chunksIn(alpha, document));
	}

	@Test
	void aRowCannotBeMovedToAnotherOrganization() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));

		var error = assertThrows(DataAccessException.class, () -> inOrganization(alpha, () -> jdbcTemplate.update(
				"UPDATE knowledge.knowledge_documents SET organization_id = ? WHERE id = ?", beta, document)));
		var message = error.getMostSpecificCause().getMessage();
		assertTrue(message.contains("row-level security") || message.contains("fk_knowledge_documents_creator"),
				message);
	}

	@Test
	void theContextDoesNotOutliveItsTransaction() {
		var alpha = createOrganization();
		var document = insertArticle(alpha, createMembership(alpha, "ADMIN"));

		assertEquals(1, countIn(alpha, document));
		assertEquals(0, countWithoutContext("SELECT count(*) FROM knowledge.knowledge_documents WHERE id = ?", document));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private UUID createOrganization() {
		return transactionTemplate.execute(transaction -> {
			var id = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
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

	private UUID insertArticle(UUID organizationId, UUID creator) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO knowledge.knowledge_documents (organization_id, created_by_membership_id, document_type, title, body)
				VALUES (?, ?, 'ARTICLE', 'Reset a password', 'Use the link on the sign-in page.') RETURNING id""",
				UUID.class, organizationId, creator));
	}

	private void insertPdf(UUID organizationId, UUID creator, String storageKey) {
		inOrganization(organizationId, () -> jdbcTemplate.update(pdfSql(), organizationId, creator, storageKey));
	}

	private void insertChunk(UUID context, UUID organizationId, UUID documentId, int index) {
		inOrganization(context, () -> jdbcTemplate.update(chunkSql(Integer.toString(index), "'Some text'", "NULL"),
				organizationId, documentId));
	}

	private UUID insertChunkReturningId(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				chunkSql("0", "'Some text'", "NULL") + " RETURNING id", UUID.class, organizationId, documentId));
	}

	private void insertVector(UUID organizationId, UUID chunkId) {
		inOrganization(organizationId,
				() -> jdbcTemplate.update(vectorSql(768), chunkId, organizationId, "gemini-embedding-001"));
	}

	/** Parameters: chunk, organization and model; the vector has the given number of dimensions. */
	private static String vectorSql(int dimensions) {
		return """
				INSERT INTO knowledge.knowledge_chunk_embeddings (chunk_id, organization_id, model, embedding)
				VALUES (?, ?, ?, array_fill(0.1::real, ARRAY[%d])::vector)""".formatted(dimensions);
	}

	private int vectorsIn(UUID organizationId, UUID chunkId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM knowledge.knowledge_chunk_embeddings WHERE chunk_id = ?", Integer.class, chunkId));
	}

	private String storageKey(UUID organizationId) {
		return organizationId + "/" + jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
	}

	private static String pdfSql() {
		return pdfSql("NULL", "'application/pdf'", "2048", SHA256);
	}

	/** Parameters: organization, creator and storage key. */
	private static String pdfSql(String body, String contentType, String size, String sha256) {
		return """
				INSERT INTO knowledge.knowledge_documents
				    (organization_id, created_by_membership_id, document_type, title, body,
				     storage_key, original_filename, content_type, size_bytes, sha256)
				VALUES (?, ?, 'PDF', 'Billing guide', %s, ?, 'billing.pdf', %s, %s, %s)"""
				.formatted(body, contentType, size, sha256);
	}

	/** Parameters: organization and document. */
	private static String chunkSql(String index, String content, String page) {
		return """
				INSERT INTO knowledge.knowledge_chunks (organization_id, document_id, chunk_index, content, page_number)
				VALUES (?, ?, %s, %s, %s)""".formatted(index, content, page);
	}

	private int countIn(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM knowledge.knowledge_documents WHERE id = ?", Integer.class, documentId));
	}

	private int chunksIn(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM knowledge.knowledge_chunks WHERE document_id = ?", Integer.class, documentId));
	}

	private int countWithoutContext(String sql, UUID id) {
		Integer count = transactionTemplate.execute(transaction -> jdbcTemplate.queryForObject(sql, Integer.class, id));
		return count == null ? -1 : count;
	}

	private void expectViolation(UUID organizationId, String constraint, String sql, Object... arguments) {
		var error = assertThrows(DataAccessException.class,
				() -> inOrganization(organizationId, () -> jdbcTemplate.update(sql, arguments)));
		var message = error.getMostSpecificCause().getMessage();
		assertTrue(message.contains(constraint), "expected " + constraint + " but got: " + message);
	}

	private void expectRowSecurityViolation(UUID organizationId, String sql, Object... arguments) {
		expectViolation(organizationId, "row-level security", sql, arguments);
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
