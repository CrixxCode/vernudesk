package com.vernudesk.knowledge.internal;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;
import com.vernudesk.knowledge.internal.ChunkSearch.ChunkMatch;
import com.vernudesk.organizations.OrganizationNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * No chunk of an outdated or withdrawn document can be found (VD-S3-06, VD-048): a change of
 * title, text or file deletes the chunks and their vectors in the same request, even if indexing
 * the new content fails later; a draft or an internal document keeps its chunks, but
 * {@link ChunkSearch} only returns those of published documents the member may read; a deleted
 * document takes its chunks with it; and nothing crosses organizations. Changes go through the
 * HTTP API as an administrator would make them; the searches run as each member, with the fake
 * embedding model's vectors as queries.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FakeEmbeddingModel.Configuration.class)
class KnowledgeChunkLifecycleIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String KNOWLEDGE = "/api/organizations/{organizationId}/knowledge";
	private static final String DOCUMENT = KNOWLEDGE + "/documents/{documentId}";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private DocumentIndexer indexer;

	@Autowired
	private ChunkSearch search;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@MockitoSpyBean
	private ChunkEmbedder embedder;

	@BeforeEach
	void emptyTheQueue() {
		// Jobs left by other test classes would be claimed here too.
		jdbcTemplate.update("DELETE FROM knowledge.indexing_jobs");
	}

	// --- Changes of content --------------------------------------------------------------------

	@Test
	void editingAnArticleDeletesItsChunksAtOnceAndIndexesTheNewText() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var customer = createMember(alpha, "CUSTOMER");
		var id = article(alpha, admin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		indexer.runOnce();
		assertEquals(List.of("Open Settings."), contentsFound(alpha, customer, "Open Settings."));

		update(alpha, admin, id, "Passwords", "Open the Security page.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");

		assertEquals(0, chunksOf(alpha, id), "the old chunks went in the same request");
		assertEquals(0, vectorsOf(alpha, id), "with their vectors");
		assertTrue(searchAs(alpha, customer, "Open Settings.").isEmpty(), "the old text is never found again");
		assertEquals("PENDING", indexingStatusOf(alpha, id));
		assertEquals(1, jobsFor(id));

		indexer.runOnce();

		assertEquals(List.of("Open the Security page."), contentsFound(alpha, customer, "Open the Security page."));
		assertEquals(1, vectorsOf(alpha, id));
	}

	@Test
	void retitlingOrReplacingTheFileOfAPdfDeletesItsChunks() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var agent = createMember(alpha, "AGENT");
		var id = pdf(alpha, admin, TestPdfs.withPages("Invoices are sent monthly"));
		update(alpha, admin, id, "Billing", null, "INTERNAL", "PUBLISHED");
		indexer.runOnce();
		assertEquals(1, chunksOf(alpha, id));

		update(alpha, admin, id, "Billing guide", null, "INTERNAL", "PUBLISHED");
		assertEquals(0, chunksOf(alpha, id), "a new title is a new content");
		indexer.runOnce();
		assertEquals(List.of("Invoices are sent monthly"), contentsFound(alpha, agent, "Invoices are sent monthly"));

		perform(multipart(HttpMethod.PUT, DOCUMENT + "/file", alpha, id).file(new MockMultipartFile("file",
				"billing.pdf", "application/pdf", TestPdfs.withPages("Invoices are sent weekly"))), admin)
			.andExpect(status().isOk());

		assertEquals(0, chunksOf(alpha, id), "the chunks of the old file went with it");
		assertEquals(0, vectorsOf(alpha, id));
		assertTrue(searchAs(alpha, agent, "Invoices are sent monthly").isEmpty());
		indexer.runOnce();
		assertEquals(List.of("Invoices are sent weekly"), contentsFound(alpha, agent, "Invoices are sent weekly"));
	}

	@Test
	void whenIndexingTheNewContentFailsNoOldChunkIsLeft() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = article(alpha, admin, "Refunds", "Refunds take five days.", "INTERNAL", "PUBLISHED");
		indexer.runOnce();

		update(alpha, admin, id, "Refunds", "Refunds take ten days.", "INTERNAL", "PUBLISHED");
		doThrow(IndexingFailure.rejectedByEmbeddingProvider()).when(embedder).embed(any());
		try {
			indexer.runOnce();
		}
		finally {
			doCallRealMethod().when(embedder).embed(any());
		}

		assertEquals("FAILED", indexingStatusOf(alpha, id));
		assertEquals(0, chunksOf(alpha, id));
		assertTrue(searchAs(alpha, admin, "Refunds take five days.").isEmpty());
	}

	@Test
	void askingToIndexAgainKeepsTheCurrentChunksUntilTheNewRunReplacesThem() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = article(alpha, admin, "Shipping", "Orders ship in two days.", "INTERNAL", "PUBLISHED");
		indexer.runOnce();
		var before = chunkIdsOf(alpha, id);

		perform(post(DOCUMENT + "/indexing", alpha, id), admin).andExpect(status().isAccepted());

		assertEquals(before, chunkIdsOf(alpha, id), "the content did not change, so its chunks are still current");
		assertEquals(List.of("Orders ship in two days."), contentsFound(alpha, admin, "Orders ship in two days."));
		indexer.runOnce();
		assertEquals(1, chunksOf(alpha, id));
		assertTrue(chunkIdsOf(alpha, id).stream().noneMatch(before::contains), "replaced by the new run");
	}

	// --- Publication and visibility --------------------------------------------------------------

	@Test
	void aDraftKeepsItsChunksButNobodyFindsThemUntilItIsPublishedAgain() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var agent = createMember(alpha, "AGENT");
		var customer = createMember(alpha, "CUSTOMER");
		var id = article(alpha, admin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		indexer.runOnce();
		var generation = generationOf(alpha, id);

		update(alpha, admin, id, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS", "DRAFT");

		assertEquals(1, chunksOf(alpha, id), "unpublishing keeps the chunks");
		assertEquals(1, vectorsOf(alpha, id));
		for (var member : List.of(admin, agent, customer)) {
			assertTrue(searchAs(alpha, member, "Open Settings.").isEmpty(), "not even those who manage the library");
		}

		update(alpha, admin, id, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");

		assertEquals(List.of("Open Settings."), contentsFound(alpha, customer, "Open Settings."));
		assertEquals(0, jobsFor(id), "publishing again needs no indexing");
		assertEquals(generation, generationOf(alpha, id));
		assertEquals("INDEXED", indexingStatusOf(alpha, id));
	}

	@Test
	void anInternalDocumentIsFoundByTheStaffButNotByCustomers() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var agent = createMember(alpha, "AGENT");
		var customer = createMember(alpha, "CUSTOMER");
		var id = article(alpha, admin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		indexer.runOnce();

		update(alpha, admin, id, "Passwords", "Open Settings.", "INTERNAL", "PUBLISHED");

		assertTrue(searchAs(alpha, customer, "Open Settings.").isEmpty());
		assertEquals(List.of("Open Settings."), contentsFound(alpha, agent, "Open Settings."));
		assertEquals(List.of("Open Settings."), contentsFound(alpha, admin, "Open Settings."));
		assertEquals(1, chunksOf(alpha, id));
	}

	@Test
	void aMatchCitesItsSourceAndCarriesNoVector() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = pdf(alpha, admin, TestPdfs.withPages("Cover", "Invoices are sent monthly"));
		update(alpha, admin, id, "Billing", null, "INTERNAL", "PUBLISHED");
		indexer.runOnce();

		var matches = searchAs(alpha, admin, "Invoices are sent monthly");

		assertEquals(2, matches.size());
		var best = matches.get(0);
		assertEquals(id, best.documentId());
		assertEquals("Billing", best.documentTitle());
		assertEquals(DocumentType.PDF, best.documentType());
		assertEquals(1, best.chunkIndex());
		assertEquals(2, best.pageNumber());
		assertEquals("Invoices are sent monthly", best.content());
		assertEquals(0.0, best.distance(), 1e-6, "the same text has the same vector");
		assertTrue(matches.get(1).distance() > best.distance(), "nearest first");
	}

	@Test
	void vectorsOfAnotherModelAreNeverCompared() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = article(alpha, admin, "Passwords", "Open Settings.", "INTERNAL", "PUBLISHED");
		indexer.runOnce();

		inOrganization(alpha, () -> jdbcTemplate.update(
				"UPDATE knowledge.knowledge_chunk_embeddings SET model = 'another-model' WHERE organization_id = ?",
				alpha));

		assertTrue(searchAs(alpha, admin, "Open Settings.").isEmpty());
		assertEquals(1, vectorsOf(alpha, id));
	}

	// --- Deleting ------------------------------------------------------------------------------

	@Test
	void deletingADocumentDeletesItsChunksAndVectors() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var id = article(alpha, admin, "Passwords", "Open Settings.", "INTERNAL", "PUBLISHED");
		indexer.runOnce();

		perform(delete(DOCUMENT, alpha, id), admin).andExpect(status().isNoContent());

		assertEquals(0, chunksOf(alpha, id));
		assertEquals(0, vectorsOf(alpha, id));
		assertTrue(searchAs(alpha, admin, "Open Settings.").isEmpty());
	}

	// --- Organizations and access --------------------------------------------------------------

	@Test
	void nothingCrossesOrganizations() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaAdmin = createMember(alpha, "ADMIN");
		var betaAdmin = createMember(beta, "ADMIN");
		var betaCustomer = createMember(beta, "CUSTOMER");
		var alphaDocument = article(alpha, alphaAdmin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS",
				"PUBLISHED");
		var betaDocument = article(beta, betaAdmin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS",
				"PUBLISHED");
		indexer.runOnce();

		var found = searchAs(beta, betaCustomer, "Open Settings.");
		assertEquals(List.of(betaDocument), found.stream().map(ChunkMatch::documentId).toList(),
				"the same text in Alpha is not found from Beta");
		assertThrows(OrganizationNotFoundException.class, () -> searchAs(alpha, betaAdmin, "Open Settings."));

		update(alpha, alphaAdmin, alphaDocument, "Passwords", "Open the Security page.", "SHARED_WITH_CUSTOMERS",
				"PUBLISHED");
		assertEquals(1, chunksOf(beta, betaDocument), "a change in Alpha deletes nothing of Beta's");
		assertEquals(1, vectorsOf(beta, betaDocument));
		// Beta's administrator cannot change Alpha's document through Beta.
		perform(put(DOCUMENT, beta, alphaDocument).contentType(MediaType.APPLICATION_JSON)
			.content(json("Hacked", "Hacked.", "SHARED_WITH_CUSTOMERS", "PUBLISHED")), betaAdmin)
			.andExpect(status().isNotFound());
	}

	@Test
	void searchingRequiresAReadPermissionAndAValidQuery() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var outsider = createMember(createOrganization(), "OWNER");

		assertThrows(OrganizationNotFoundException.class, () -> searchAs(alpha, outsider, "Anything."));
		assertThrows(IllegalArgumentException.class,
				() -> as(admin, () -> transactionTemplate.execute(t -> search.search(alpha, new float[3], 5))));
		assertThrows(IllegalArgumentException.class, () -> as(admin, () -> transactionTemplate
			.execute(t -> search.search(alpha, FakeEmbeddingModel.vectorOf("Anything."), ChunkSearch.MAX_RESULTS + 1))));
		// Without an authenticated account there is no member, and nothing is searched.
		assertThrows(AuthenticationCredentialsNotFoundException.class, () -> transactionTemplate
			.execute(t -> search.search(alpha, FakeEmbeddingModel.vectorOf("Anything."), 5)));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	private List<ChunkMatch> searchAs(UUID organizationId, Member member, String text) {
		return as(member, () -> transactionTemplate
			.execute(transaction -> search.search(organizationId, FakeEmbeddingModel.vectorOf(text), 5)));
	}

	/** The contents of the matches at distance zero: the chunks with exactly that text. */
	private List<String> contentsFound(UUID organizationId, Member member, String text) {
		return searchAs(organizationId, member, text).stream()
			.filter(match -> match.distance() < 1e-6)
			.map(ChunkMatch::content)
			.toList();
	}

	/** Runs as the member whose session this is, like a request of theirs would. */
	private <T> T as(Member member, Supplier<T> work) {
		var context = (SecurityContext) member.session()
			.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
		SecurityContextHolder.setContext(context);
		try {
			return work.get();
		}
		finally {
			SecurityContextHolder.clearContext();
		}
	}

	private UUID article(UUID organizationId, Member admin, String title, String body, String visibility,
			String publication) throws Exception {
		var id = idOf(perform(post(KNOWLEDGE + "/articles", organizationId).contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\": \"%s\", \"body\": \"%s\", \"visibility\": \"%s\"}".formatted(title, body, visibility)),
				admin).andExpect(status().isCreated()));
		if (publication.equals("PUBLISHED")) {
			update(organizationId, admin, id, title, body, visibility, publication);
		}
		return id;
	}

	/** An internal draft titled {@code Guide}. */
	private UUID pdf(UUID organizationId, Member admin, byte[] content) throws Exception {
		return idOf(perform(multipart(KNOWLEDGE + "/pdfs", organizationId)
			.file(new MockMultipartFile("file", "guide.pdf", "application/pdf", content)), admin)
			.andExpect(status().isCreated()));
	}

	private void update(UUID organizationId, Member admin, UUID documentId, String title, String body,
			String visibility, String publication) throws Exception {
		perform(put(DOCUMENT, organizationId, documentId).contentType(MediaType.APPLICATION_JSON)
			.content(json(title, body, visibility, publication)), admin).andExpect(status().isOk());
	}

	private static String json(String title, String body, String visibility, String publication) {
		return "{\"title\": \"%s\", \"body\": %s, \"visibility\": \"%s\", \"publicationStatus\": \"%s\"}".formatted(
				title, body == null ? "null" : "\"" + body + "\"", visibility, publication);
	}

	private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request, Member member) throws Exception {
		return mockMvc.perform(request.session(member.session()).with(csrf()));
	}

	private static UUID idOf(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
	}

	private int chunksOf(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM knowledge.knowledge_chunks WHERE document_id = ?", Integer.class, documentId));
	}

	private List<UUID> chunkIdsOf(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForList(
				"SELECT id FROM knowledge.knowledge_chunks WHERE document_id = ? ORDER BY chunk_index", UUID.class,
				documentId));
	}

	private int vectorsOf(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				SELECT count(*) FROM knowledge.knowledge_chunk_embeddings e
				JOIN knowledge.knowledge_chunks c ON c.organization_id = e.organization_id AND c.id = e.chunk_id
				WHERE c.document_id = ?""", Integer.class, documentId));
	}

	private String indexingStatusOf(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT indexing_status FROM knowledge.knowledge_documents WHERE id = ?", String.class, documentId));
	}

	private long generationOf(UUID organizationId, UUID documentId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT indexing_generation FROM knowledge.knowledge_documents WHERE id = ?", Long.class, documentId));
	}

	private int jobsFor(UUID documentId) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM knowledge.indexing_jobs WHERE document_id = ?",
				Integer.class, documentId);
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
