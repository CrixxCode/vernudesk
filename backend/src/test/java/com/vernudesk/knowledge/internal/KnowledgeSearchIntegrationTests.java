package com.vernudesk.knowledge.internal;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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

import com.google.genai.errors.ClientException;
import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;
import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSearch;
import com.vernudesk.knowledge.KnowledgeSearchUnavailableException;
import com.vernudesk.knowledge.KnowledgeSourceType;
import com.vernudesk.organizations.OrganizationNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The public search of the knowledge library for the assistant (VD-S4-02): a question in text
 * returns the excerpts the member may read, with their sources, and nothing else. The membership
 * is checked before the question goes to the embedding provider, so a question about another
 * organization never leaves the backend; a missing or failing provider is reported as
 * unavailable, without the question in the message. Documents go through the HTTP API as an
 * administrator would make them, and the searches run as each member, with the fake embedding
 * model: a question equal to a chunk's text finds it at distance zero.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FakeEmbeddingModel.Configuration.class)
class KnowledgeSearchIntegrationTests {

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
	private KnowledgeSearch search;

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

	@Test
	void eachMemberFindsOnlyThePublishedExcerptsTheyMayRead() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var agent = createMember(alpha, "AGENT");
		var customer = createMember(alpha, "CUSTOMER");
		var shared = article(alpha, admin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		var internal = article(alpha, admin, "Passwords for staff", "Open Settings.", "INTERNAL", "PUBLISHED");
		// The same text in a draft, indexed too: it is never found, not even by those who manage the library.
		var draft = article(alpha, admin, "Passwords (new)", "Open Settings.", "SHARED_WITH_CUSTOMERS", "DRAFT");
		indexer.runOnce();
		assertEquals("INDEXED", transactionTemplate.execute(transaction -> {
			bind(alpha);
			return jdbcTemplate.queryForObject("SELECT indexing_status FROM knowledge.knowledge_documents WHERE id = ?",
					String.class, draft);
		}), "the draft has chunks and vectors too");
		assertTrue(search.isAvailable());

		assertEquals(Set.of(shared), documentsFound(alpha, customer, "Open Settings."));
		assertEquals(Set.of(shared, internal), documentsFound(alpha, agent, "Open Settings."));
		assertEquals(Set.of(shared, internal), documentsFound(alpha, admin, "Open Settings."));
	}

	@Test
	void anExcerptCitesItsSourceAndTheQuestionIsSentStripped() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var article = article(alpha, admin, "Passwords", "Open Settings.", "INTERNAL", "PUBLISHED");
		var pdf = pdf(alpha, admin, TestPdfs.withPages("Cover", "Invoices are sent monthly"));
		update(alpha, admin, pdf, "Billing", null, "INTERNAL", "PUBLISHED");
		indexer.runOnce();

		var fromArticle = searchAs(alpha, admin, "  Open Settings.\n", 5).get(0);
		verify(embedder).embedQuery("Open Settings.");
		assertEquals(article, fromArticle.documentId());
		assertEquals("Passwords", fromArticle.documentTitle());
		assertEquals(KnowledgeSourceType.ARTICLE, fromArticle.sourceType());
		assertNull(fromArticle.pageNumber());
		assertEquals("Open Settings.", fromArticle.content());
		assertEquals(0.0, fromArticle.distance(), 1e-6);

		var fromPdf = searchAs(alpha, admin, "Invoices are sent monthly", 1);
		assertEquals(1, fromPdf.size(), "no more than the limit");
		assertEquals(pdf, fromPdf.get(0).documentId());
		assertEquals("Billing", fromPdf.get(0).documentTitle());
		assertEquals(KnowledgeSourceType.PDF, fromPdf.get(0).sourceType());
		assertEquals(2, fromPdf.get(0).pageNumber());
		assertEquals(1, fromPdf.get(0).chunkIndex());
	}

	@Test
	void aQuestionAboutAnotherOrganizationNeverLeavesTheBackend() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaAdmin = createMember(alpha, "ADMIN");
		var betaAdmin = createMember(beta, "ADMIN");
		var betaCustomer = createMember(beta, "CUSTOMER");
		article(alpha, alphaAdmin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		var betaDocument = article(beta, betaAdmin, "Passwords", "Open Settings.", "SHARED_WITH_CUSTOMERS",
				"PUBLISHED");
		indexer.runOnce();

		assertEquals(Set.of(betaDocument), documentsFound(beta, betaCustomer, "Open Settings."),
				"the same text in Alpha is not found from Beta");

		clearInvocations(embedder);
		assertThrows(OrganizationNotFoundException.class, () -> searchAs(alpha, betaAdmin, "Open Settings.", 5));
		assertThrows(AuthenticationCredentialsNotFoundException.class,
				() -> search.search(alpha, "Open Settings.", 5));
		verify(embedder, never()).embedQuery(any());
	}

	@Test
	void withoutAnEmbeddingModelTheSearchIsUnavailableButMembershipComesFirst() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var outsider = createMember(createOrganization(), "OWNER");
		doReturn(false).when(embedder).isAvailable();

		assertFalse(search.isAvailable());
		assertThrows(KnowledgeSearchUnavailableException.class, () -> searchAs(alpha, admin, "Open Settings.", 5));
		assertThrows(OrganizationNotFoundException.class, () -> searchAs(alpha, outsider, "Open Settings.", 5));
		verify(embedder, never()).embedQuery(any());
	}

	@Test
	void aFailingProviderIsUnavailableWithoutTheQuestionInTheMessage() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var error = new ClientException(429, "RESOURCE_EXHAUSTED", "quota");
		doThrow(error).when(embedder).embedQuery(any());

		var failure = assertThrows(KnowledgeSearchUnavailableException.class,
				() -> searchAs(alpha, admin, "My card number is 4111", 5));

		assertSame(error, failure.getCause());
		assertFalse(failure.getMessage().contains("4111"));
	}

	@Test
	void aBlankQuestionOrALimitOutOfRangeIsRejectedBeforeAnything() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");

		for (var question : new String[] { null, "", "   " }) {
			assertThrows(IllegalArgumentException.class, () -> searchAs(alpha, admin, question, 5));
		}
		assertThrows(IllegalArgumentException.class, () -> searchAs(alpha, admin, "Open Settings.", 0));
		assertThrows(IllegalArgumentException.class,
				() -> searchAs(alpha, admin, "Open Settings.", KnowledgeSearch.MAX_EXCERPTS + 1));
		verify(embedder, never()).embedQuery(any());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	private List<KnowledgeExcerpt> searchAs(UUID organizationId, Member member, String question, int limit) {
		return as(member, () -> search.search(organizationId, question, limit));
	}

	/** The documents of the excerpts at distance zero: those with exactly that text. */
	private Set<UUID> documentsFound(UUID organizationId, Member member, String text) {
		return searchAs(organizationId, member, text, KnowledgeSearch.MAX_EXCERPTS).stream()
			.filter(excerpt -> excerpt.distance() < 1e-6)
			.map(KnowledgeExcerpt::documentId)
			.collect(Collectors.toSet());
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
		var json = "{\"title\": \"%s\", \"body\": %s, \"visibility\": \"%s\", \"publicationStatus\": \"%s\"}".formatted(
				title, body == null ? "null" : "\"" + body + "\"", visibility, publication);
		perform(put(DOCUMENT, organizationId, documentId).contentType(MediaType.APPLICATION_JSON).content(json), admin)
			.andExpect(status().isOk());
	}

	private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request, Member member) throws Exception {
		return mockMvc.perform(request.session(member.session()).with(csrf()));
	}

	private static UUID idOf(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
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
		var membershipId = transactionTemplate.execute(transaction -> {
			bind(organizationId);
			return jdbcTemplate.queryForObject("""
					INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
					VALUES (?, ?, ?) RETURNING id""", UUID.class, organizationId, userId, role);
		});
		var login = mockMvc.perform(post("/api/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return new Member(membershipId, (MockHttpSession) login.getRequest().getSession(false));
	}

	/** Same transaction-local setting as {@code OrganizationDatabaseContext}, which is internal to its module. */
	private void bind(UUID organizationId) {
		jdbcTemplate.queryForObject("SELECT set_config('app.current_organization_id', ?, true)", String.class,
				organizationId.toString());
	}
}
