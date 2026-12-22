package com.vernudesk.knowledge.internal;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Managing the knowledge base through the API (VD-S3-02): only owners and administrators of the
 * organization, validated articles and PDF files, reindexing only when the content changes, and
 * files that follow their document when it is replaced or deleted.
 */
@SpringBootTest
@AutoConfigureMockMvc
class KnowledgeApiIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String KNOWLEDGE = "/api/organizations/{organizationId}/knowledge";
	private static final String ARTICLES = KNOWLEDGE + "/articles";
	private static final String PDFS = KNOWLEDGE + "/pdfs";
	private static final String DOCUMENTS = KNOWLEDGE + "/documents";
	private static final String DOCUMENT = DOCUMENTS + "/{documentId}";
	private static final String FILE = DOCUMENT + "/file";

	private static final byte[] PDF = "%PDF-1.7\n1 0 obj\n".getBytes(StandardCharsets.US_ASCII);
	private static final byte[] OTHER_PDF = "%PDF-2.0\n2 0 obj\n".getBytes(StandardCharsets.US_ASCII);

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private KnowledgeDocumentRepository documents;

	// --- Articles ------------------------------------------------------------------------------

	@Test
	void anAdministratorWritesAnArticleThatStartsAsAnInternalDraft() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");

		var id = idOf(createArticle(alpha, admin, "{\"title\": \"  Reset a password \", \"body\": \"Use the link.\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.type").value("ARTICLE"))
			.andExpect(jsonPath("$.title").value("Reset a password"))
			.andExpect(jsonPath("$.body").value("Use the link."))
			.andExpect(jsonPath("$.file").doesNotExist())
			.andExpect(jsonPath("$.visibility").value("INTERNAL"))
			.andExpect(jsonPath("$.publicationStatus").value("DRAFT"))
			.andExpect(jsonPath("$.indexingStatus").value("PENDING"))
			.andExpect(jsonPath("$.createdByMembershipId").value(admin.membershipId().toString()))
			.andExpect(jsonPath("$.createdByName").value("Member"))
			.andExpect(jsonPath("$.createdAt").exists()));

		perform(get(DOCUMENT, alpha, id), admin).andExpect(status().isOk())
			.andExpect(jsonPath("$.body").value("Use the link."));
		var owner = createMember(alpha, "OWNER");
		createArticle(alpha, owner,
				"{\"title\": \"Prices\", \"body\": \"Plans and prices.\", \"visibility\": \"SHARED_WITH_CUSTOMERS\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.visibility").value("SHARED_WITH_CUSTOMERS"));
		perform(get(DOCUMENTS, alpha), admin).andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[*].title").value(contains("Prices", "Reset a password")))
			.andExpect(jsonPath("$[0].body").doesNotExist());
	}

	@Test
	void articlesAreValidated() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");

		expectBadRequest(createArticle(alpha, admin, "{\"title\": \"  \", \"body\": \"Text\"}"));
		expectBadRequest(createArticle(alpha, admin, "{\"body\": \"Text\"}"));
		expectBadRequest(createArticle(alpha, admin, "{\"title\": \"%s\", \"body\": \"Text\"}".formatted("x".repeat(201))));
		expectBadRequest(createArticle(alpha, admin, "{\"title\": \"Title\", \"body\": \" \"}"));
		expectBadRequest(createArticle(alpha, admin,
				"{\"title\": \"Title\", \"body\": \"%s\"}".formatted("x".repeat(100_001))));
		expectBadRequest(createArticle(alpha, admin,
				"{\"title\": \"Title\", \"body\": \"Text\", \"visibility\": \"TEAM_RESTRICTED\"}"));
		assertEquals(0, documentsIn(alpha));
	}

	// --- PDF files -----------------------------------------------------------------------------

	@Test
	void anAdministratorUploadsAPdfAndDownloadsItBack() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");

		var id = idOf(perform(multipart(PDFS, alpha).file(pdf("Billing guide.pdf", PDF)), admin)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.type").value("PDF"))
			.andExpect(jsonPath("$.title").value("Billing guide"))
			.andExpect(jsonPath("$.body").doesNotExist())
			.andExpect(jsonPath("$.file.filename").value("Billing guide.pdf"))
			.andExpect(jsonPath("$.file.contentType").value("application/pdf"))
			.andExpect(jsonPath("$.file.sizeBytes").value(PDF.length))
			.andExpect(jsonPath("$.indexingStatus").value("PENDING"))
			.andExpect(content().string(not(containsString("storage"))))
			.andExpect(content().string(not(containsString("sha256")))));

		var download = perform(get(FILE, alpha, id), admin)
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
			.andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, PDF.length))
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment;")))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
			.andReturn();
		assertArrayEquals(PDF, download.getResponse().getContentAsByteArray());
		var stored = inOrganization(alpha, () -> documents.findById(id).orElseThrow());
		assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(PDF), stored.getSha256());
		assertTrue(stored.getStorageKey().startsWith(alpha + "/"));
		assertEquals(1, storedFiles(alpha));

		perform(multipart(PDFS, alpha).file(pdf("scan.pdf", PDF)).param("title", "Contract")
			.param("visibility", "SHARED_WITH_CUSTOMERS"), admin)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.title").value("Contract"))
			.andExpect(jsonPath("$.visibility").value("SHARED_WITH_CUSTOMERS"));
	}

	@Test
	void onlyPdfFilesWithAPdfNameAreAccepted() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");

		expectBadRequest(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", "<html>".getBytes(StandardCharsets.UTF_8))),
				admin));
		expectBadRequest(perform(multipart(PDFS, alpha).file(pdf("guide.txt", PDF)), admin));
		expectBadRequest(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", new byte[0])), admin));
		expectBadRequest(perform(multipart(PDFS, alpha).file(pdf("../", PDF)), admin));
		expectBadRequest(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)).param("title", " "), admin));
		expectBadRequest(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)).param("visibility", "PUBLIC"),
				admin));
		perform(multipart(PDFS, alpha), admin).andExpect(status().isBadRequest());

		var tooLarge = new byte[(int) PdfUpload.MAX_SIZE_BYTES + 1];
		System.arraycopy(PDF, 0, tooLarge, 0, PDF.length);
		perform(multipart(PDFS, alpha).file(pdf("large.pdf", tooLarge)), admin)
			.andExpect(status().isPayloadTooLarge())
			.andExpect(jsonPath("$.detail").value("A PDF can be at most 20 MB."));

		assertEquals(0, documentsIn(alpha));
		assertEquals(0, storedFiles(alpha), "a refused file is never stored");
	}

	// --- Changes -------------------------------------------------------------------------------

	@Test
	void anewTitleOrTextSendsTheArticleBackToBeIndexedButVisibilityAndPublicationDoNot() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = idOf(createArticle(alpha, admin, "{\"title\": \"Reset\", \"body\": \"Old text.\"}"));
		markIndexed(alpha, id);

		update(alpha, id, admin, "Reset", "Old text.", "SHARED_WITH_CUSTOMERS", "PUBLISHED")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.visibility").value("SHARED_WITH_CUSTOMERS"))
			.andExpect(jsonPath("$.publicationStatus").value("PUBLISHED"))
			.andExpect(jsonPath("$.indexingStatus").value("INDEXED"));

		update(alpha, id, admin, "Reset a password", "New text.", "SHARED_WITH_CUSTOMERS", "PUBLISHED")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("Reset a password"))
			.andExpect(jsonPath("$.body").value("New text."))
			.andExpect(jsonPath("$.indexingStatus").value("PENDING"))
			.andExpect(jsonPath("$.indexedAt").doesNotExist());

		update(alpha, id, admin, "Reset a password", "New text.", "INTERNAL", "DRAFT")
			.andExpect(jsonPath("$.visibility").value("INTERNAL"))
			.andExpect(jsonPath("$.publicationStatus").value("DRAFT"));
	}

	@Test
	void sendingTheCurrentValuesChangesNothing() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = idOf(createArticle(alpha, admin, "{\"title\": \"Reset\", \"body\": \"Text.\"}"));
		markIndexed(alpha, id);
		var before = updatedAtOf(alpha, id);

		update(alpha, id, admin, " Reset ", " Text. ", "INTERNAL", "DRAFT")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.indexingStatus").value("INDEXED"));

		assertEquals(before, updatedAtOf(alpha, id), "nothing was written");
	}

	private String updatedAtOf(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT updated_at::text FROM knowledge.knowledge_documents WHERE id = ?", String.class, documentId));
	}

	@Test
	void changesAreValidated() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var article = idOf(createArticle(alpha, admin, "{\"title\": \"Reset\", \"body\": \"Text.\"}"));
		var pdf = idOf(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)), admin));

		expectBadRequest(update(alpha, article, admin, "Reset", null, "INTERNAL", "DRAFT"));
		expectBadRequest(update(alpha, article, admin, "", "Text.", "INTERNAL", "DRAFT"));
		expectBadRequest(perform(put(DOCUMENT, alpha, article).contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\": \"Reset\", \"body\": \"Text.\", \"publicationStatus\": \"DRAFT\"}"), admin));
		expectBadRequest(update(alpha, article, admin, "Reset", "Text.", "INTERNAL", "ARCHIVED"));
		update(alpha, pdf, admin, "Guide", "A text for a PDF.", "INTERNAL", "DRAFT")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("A PDF document has no text: send only its title."));
		update(alpha, pdf, admin, "Guide 2027", null, "INTERNAL", "PUBLISHED")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("Guide 2027"))
			.andExpect(jsonPath("$.file.filename").value("guide.pdf"));
	}

	@Test
	void replacingTheFileKeepsTheDocumentAndDeletesThePreviousFile() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = idOf(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)).param("visibility",
				"SHARED_WITH_CUSTOMERS"), admin));
		update(alpha, id, admin, "Guide", null, "SHARED_WITH_CUSTOMERS", "PUBLISHED").andExpect(status().isOk());
		markIndexed(alpha, id);
		var previousKey = inOrganization(alpha, () -> documents.findById(id).orElseThrow().getStorageKey());

		replaceFile(alpha, id, admin, pdf("guide-2027.pdf", OTHER_PDF))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.title").value("Guide"))
			.andExpect(jsonPath("$.file.filename").value("guide-2027.pdf"))
			.andExpect(jsonPath("$.visibility").value("SHARED_WITH_CUSTOMERS"))
			.andExpect(jsonPath("$.publicationStatus").value("PUBLISHED"))
			.andExpect(jsonPath("$.indexingStatus").value("PENDING"));

		assertArrayEquals(OTHER_PDF, perform(get(FILE, alpha, id), admin).andReturn().getResponse()
			.getContentAsByteArray());
		assertFalse(Files.exists(TestDatabase.STORAGE_ROOT.resolve(previousKey)), "the previous file is deleted");
		assertEquals(1, storedFiles(alpha));
	}

	@Test
	void aRefusedReplacementKeepsTheCurrentFile() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var pdf = idOf(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)), admin));
		var article = idOf(createArticle(alpha, admin, "{\"title\": \"Reset\", \"body\": \"Text.\"}"));

		expectBadRequest(replaceFile(alpha, pdf, admin, pdf("guide.pdf", "not a pdf".getBytes(StandardCharsets.UTF_8))));
		replaceFile(alpha, article, admin, pdf("guide.pdf", PDF))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("Only a PDF document has a file."));
		perform(get(FILE, alpha, article), admin).andExpect(status().isConflict());

		assertArrayEquals(PDF, perform(get(FILE, alpha, pdf), admin).andReturn().getResponse().getContentAsByteArray());
		assertEquals(1, storedFiles(alpha));
	}

	// --- Indexing queue (VD-S3-04) -------------------------------------------------------------

	@Test
	void contentChangesQueueTheirGenerationInTheSameRequest() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var article = idOf(createArticle(alpha, admin, "{\"title\": \"Reset\", \"body\": \"Text.\"}"));
		var pdf = idOf(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)), admin));
		assertEquals(0L, queuedGeneration(article));
		assertEquals(0L, queuedGeneration(pdf));

		consumeJob(article);
		update(alpha, article, admin, "Reset", "Text.", "SHARED_WITH_CUSTOMERS", "PUBLISHED").andExpect(status().isOk());
		assertEquals(null, queuedGeneration(article), "visibility and publication queue nothing");

		update(alpha, article, admin, "Reset", "New text.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		assertEquals(1L, queuedGeneration(article));
		replaceFile(alpha, pdf, admin, pdf("guide-2.pdf", OTHER_PDF)).andExpect(status().isOk());
		assertEquals(1L, queuedGeneration(pdf));
	}

	@Test
	void anAdministratorAsksToIndexADocumentAgain() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = idOf(createArticle(alpha, admin, "{\"title\": \"Reset\", \"body\": \"Text.\"}"));
		consumeJob(id);
		inOrganization(alpha, () -> jdbcTemplate.update("""
				UPDATE knowledge.knowledge_documents SET indexing_status = 'FAILED', indexing_error = 'Broken'
				WHERE id = ?""", id));

		perform(post(DOCUMENT + "/indexing", alpha, id), admin)
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.indexingStatus").value("PENDING"))
			.andExpect(jsonPath("$.indexingError").doesNotExist());
		assertEquals(1L, queuedGeneration(id));

		for (var role : new String[] { "AGENT", "CUSTOMER" }) {
			perform(post(DOCUMENT + "/indexing", alpha, id), createMember(alpha, role)).andExpect(status().isForbidden());
		}
		var beta = createOrganization();
		expectNotFound(perform(post(DOCUMENT + "/indexing", beta, id), createMember(beta, "OWNER")));
	}

	// --- Deletion ------------------------------------------------------------------------------

	@Test
	void deletingADocumentRemovesItsChunksAndItsFile() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var pdf = idOf(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)), admin));
		var article = idOf(createArticle(alpha, admin, "{\"title\": \"Reset\", \"body\": \"Text.\"}"));
		addChunk(alpha, pdf);
		addChunk(alpha, article);

		perform(delete(DOCUMENT, alpha, pdf), admin).andExpect(status().isNoContent());
		perform(delete(DOCUMENT, alpha, article), admin).andExpect(status().isNoContent());

		assertEquals(0, documentsIn(alpha));
		assertEquals(0, inOrganization(alpha, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM knowledge.knowledge_chunks WHERE organization_id = ?", Integer.class, alpha)));
		assertEquals(0, storedFiles(alpha));
		expectNotFound(perform(get(DOCUMENT, alpha, pdf), admin));
		expectNotFound(perform(delete(DOCUMENT, alpha, pdf), admin));
	}

	// --- Authorization -------------------------------------------------------------------------

	@Test
	void agentsAndCustomersCannotManageTheLibrary() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = idOf(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)), admin));

		for (var role : new String[] { "AGENT", "CUSTOMER" }) {
			var member = createMember(alpha, role);
			// They read, but not a draft (VD-S3-03).
			perform(get(DOCUMENTS, alpha), member).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
			expectNotFound(perform(get(DOCUMENT, alpha, id), member));
			expectNotFound(perform(get(FILE, alpha, id), member));
			createArticle(alpha, member, "{\"title\": \"Title\", \"body\": \"Text\"}").andExpect(status().isForbidden());
			perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)), member).andExpect(status().isForbidden());
			update(alpha, id, member, "Hijacked", null, "SHARED_WITH_CUSTOMERS", "PUBLISHED")
				.andExpect(status().isForbidden());
			replaceFile(alpha, id, member, pdf("other.pdf", OTHER_PDF)).andExpect(status().isForbidden());
			perform(delete(DOCUMENT, alpha, id), member).andExpect(status().isForbidden());
		}

		var unchanged = inOrganization(alpha, () -> documents.findById(id).orElseThrow());
		assertEquals("guide", unchanged.getTitle());
		assertEquals(DocumentVisibility.INTERNAL, unchanged.getVisibility());
		assertEquals(1, documentsIn(alpha));
		assertEquals(1, storedFiles(alpha));
	}

	@Test
	void anotherOrganizationsOwnerCannotReachTheDocuments() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaAdmin = createMember(alpha, "ADMIN");
		var betaOwner = createMember(beta, "OWNER");
		var id = idOf(perform(multipart(PDFS, alpha).file(pdf("guide.pdf", PDF)), alphaAdmin));

		perform(get(DOCUMENTS, alpha), betaOwner).andExpect(status().isNotFound());
		perform(get(DOCUMENT, alpha, id), betaOwner).andExpect(status().isNotFound());
		createArticle(alpha, betaOwner, "{\"title\": \"Title\", \"body\": \"Text\"}").andExpect(status().isNotFound());

		// Through its own organization, Beta's owner asks for Alpha's document id.
		expectNotFound(perform(get(DOCUMENT, beta, id), betaOwner));
		expectNotFound(perform(get(FILE, beta, id), betaOwner));
		expectNotFound(update(beta, id, betaOwner, "Hijacked", null, "SHARED_WITH_CUSTOMERS", "PUBLISHED"));
		expectNotFound(replaceFile(beta, id, betaOwner, pdf("other.pdf", OTHER_PDF)));
		expectNotFound(perform(delete(DOCUMENT, beta, id), betaOwner));
		perform(get(DOCUMENTS, beta), betaOwner).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));

		assertEquals("guide", inOrganization(alpha, () -> documents.findById(id).orElseThrow().getTitle()));
		assertEquals(1, storedFiles(alpha));
		assertEquals(0, storedFiles(beta), "the refused replacement left no file behind");
	}

	@Test
	void requiresAnAuthenticatedSessionAndACsrfToken() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");

		mockMvc.perform(get(DOCUMENTS, alpha)).andExpect(status().isUnauthorized());
		mockMvc.perform(post(ARTICLES, alpha).session(admin.session())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\": \"Title\", \"body\": \"Text\"}")).andExpect(status().isForbidden());
		assertEquals(0, documentsIn(alpha));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	private static MockMultipartFile pdf(String filename, byte[] content) {
		return new MockMultipartFile("file", filename, "application/pdf", content);
	}

	private ResultActions createArticle(UUID organizationId, Member member, String json) throws Exception {
		return perform(post(ARTICLES, organizationId).contentType(MediaType.APPLICATION_JSON).content(json), member);
	}

	private ResultActions update(UUID organizationId, UUID documentId, Member member, String title, String body,
			String visibility, String publication) throws Exception {
		var json = "{\"title\": %s, \"body\": %s, \"visibility\": \"%s\", \"publicationStatus\": \"%s\"}".formatted(
				quoted(title), quoted(body), visibility, publication);
		return perform(put(DOCUMENT, organizationId, documentId).contentType(MediaType.APPLICATION_JSON).content(json),
				member);
	}

	private ResultActions replaceFile(UUID organizationId, UUID documentId, Member member, MockMultipartFile file)
			throws Exception {
		return perform(multipart(HttpMethod.PUT, FILE, organizationId, documentId).file(file), member);
	}

	private static String quoted(String value) {
		return value == null ? "null" : "\"" + value + "\"";
	}

	private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request, Member member) throws Exception {
		return mockMvc.perform(request.session(member.session()).with(csrf()));
	}

	private static UUID idOf(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
	}

	private static void expectBadRequest(ResultActions result) throws Exception {
		result.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private static void expectNotFound(ResultActions result) throws Exception {
		result.andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("The document was not found."));
	}

	/** The generation queued for the document, or null if none is queued. */
	private Long queuedGeneration(UUID documentId) {
		return jdbcTemplate.query("SELECT generation FROM knowledge.indexing_jobs WHERE document_id = ?",
				(row, number) -> row.getLong(1), documentId).stream().findFirst().orElse(null);
	}

	/** As the indexer does once it is done with a job. */
	private void consumeJob(UUID documentId) {
		jdbcTemplate.update("DELETE FROM knowledge.indexing_jobs WHERE document_id = ?", documentId);
	}

	/** What an indexing run would leave, to check which changes send the document back. */
	private void markIndexed(UUID organizationId, UUID documentId) {
		inOrganization(organizationId, () -> jdbcTemplate.update("""
				UPDATE knowledge.knowledge_documents SET indexing_status = 'INDEXED', indexed_at = now()
				WHERE id = ?""", documentId));
	}

	private void addChunk(UUID organizationId, UUID documentId) {
		inOrganization(organizationId, () -> jdbcTemplate.update("""
				INSERT INTO knowledge.knowledge_chunks (organization_id, document_id, chunk_index, content)
				VALUES (?, ?, 0, 'Some text')""", organizationId, documentId));
	}

	private int documentsIn(UUID organizationId) {
		return inOrganization(organizationId,
				() -> documents.findByOrganizationIdOrderByUpdatedAtDesc(organizationId).size());
	}

	/** Files under the organization's prefix in the test storage directory. */
	private static long storedFiles(UUID organizationId) throws Exception {
		var directory = TestDatabase.STORAGE_ROOT.resolve(organizationId.toString());
		if (!Files.isDirectory(directory)) {
			return 0;
		}
		try (var files = Files.list(directory)) {
			return files.count();
		}
	}

	private UUID createOrganization() {
		return transactionTemplate.execute(transaction -> {
			var id = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
			bind(id);
			jdbcTemplate.update(
					"INSERT INTO organizations.organizations (id, slug, name, status) VALUES (?, ?, ?, 'ACTIVE')", id,
					"org-" + UUID.randomUUID(), "Organization");
			return id;
		});
	}

	private Member createMember(UUID organizationId, String role) throws Exception {
		var email = "member-" + UUID.randomUUID() + "@example.com";
		var userId = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				email, "Member");
		jdbcTemplate.update("INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, ?)",
				userId, passwordEncoder.encode(PASSWORD));
		var membershipId = inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, ?) RETURNING id""", UUID.class, organizationId, userId, role));
		var login = mockMvc.perform(post("/api/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return new Member(membershipId, (MockHttpSession) login.getRequest().getSession(false));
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
