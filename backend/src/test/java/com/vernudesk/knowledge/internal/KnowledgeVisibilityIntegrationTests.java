package com.vernudesk.knowledge.internal;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Reading the knowledge base by visibility and publication (VD-S3-03, VD-015, ADR-0006): owners
 * and administrators read the whole library, the staff read what is published, customers only
 * what is published and shared, and nobody reads another organization's documents.
 */
@SpringBootTest
@AutoConfigureMockMvc
class KnowledgeVisibilityIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String KNOWLEDGE = "/api/organizations/{organizationId}/knowledge";
	private static final String DOCUMENTS = KNOWLEDGE + "/documents";
	private static final String DOCUMENT = DOCUMENTS + "/{documentId}";
	private static final String FILE = DOCUMENT + "/file";

	private static final byte[] INTERNAL_PDF = "%PDF-1.7\ninternal\n".getBytes(StandardCharsets.US_ASCII);
	private static final byte[] SHARED_PDF = "%PDF-1.7\nshared\n".getBytes(StandardCharsets.US_ASCII);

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

	@Test
	void administratorsReadTheWholeLibraryWithItsManagementData() throws Exception {
		var library = createLibrary();

		perform(get(DOCUMENTS, library.organizationId()), library.admin())
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(6)))
			.andExpect(jsonPath("$[*].indexingStatus").value(containsInAnyOrder("PENDING", "PENDING", "PENDING",
					"PENDING", "PENDING", "PENDING")))
			.andExpect(jsonPath("$[0].createdByName").value("Member"));
		perform(get(DOCUMENT, library.organizationId(), library.internalDraft()), library.admin())
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.publicationStatus").value("DRAFT"));
	}

	@Test
	void theStaffReadPublishedDocumentsOfAnyVisibilityButNoDrafts() throws Exception {
		var library = createLibrary();
		var agent = createMember(library.organizationId(), "AGENT");

		perform(get(DOCUMENTS, library.organizationId()), agent)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id").value(containsInAnyOrder(library.internalArticle().toString(),
					library.sharedArticle().toString(), library.internalPdf().toString(),
					library.sharedPdf().toString())))
			.andExpect(jsonPath("$[0].indexingStatus").doesNotExist())
			.andExpect(jsonPath("$[0].createdByMembershipId").doesNotExist())
			.andExpect(jsonPath("$[0].createdByName").doesNotExist());

		perform(get(DOCUMENT, library.organizationId(), library.internalArticle()), agent)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.body").value("Internal procedure."))
			.andExpect(jsonPath("$.visibility").value("INTERNAL"))
			.andExpect(jsonPath("$.indexingStatus").doesNotExist())
			.andExpect(jsonPath("$.indexingError").doesNotExist());
		assertArrayEquals(INTERNAL_PDF, download(library.organizationId(), library.internalPdf(), agent));
		expectNotFound(perform(get(DOCUMENT, library.organizationId(), library.internalDraft()), agent));
		expectNotFound(perform(get(DOCUMENT, library.organizationId(), library.sharedDraft()), agent));
	}

	@Test
	void customersReadOnlyPublishedDocumentsSharedWithThem() throws Exception {
		var library = createLibrary();
		var customer = createMember(library.organizationId(), "CUSTOMER");

		perform(get(DOCUMENTS, library.organizationId()), customer)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id").value(containsInAnyOrder(library.sharedArticle().toString(),
					library.sharedPdf().toString())))
			.andExpect(jsonPath("$[*].visibility").value(containsInAnyOrder("SHARED_WITH_CUSTOMERS",
					"SHARED_WITH_CUSTOMERS")));

		perform(get(DOCUMENT, library.organizationId(), library.sharedArticle()), customer)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.body").value("How to reset your password."))
			.andExpect(jsonPath("$.createdByName").doesNotExist());
		assertArrayEquals(SHARED_PDF, download(library.organizationId(), library.sharedPdf(), customer));

		for (var hidden : new UUID[] { library.internalArticle(), library.internalPdf(), library.internalDraft(),
				library.sharedDraft() }) {
			expectNotFound(perform(get(DOCUMENT, library.organizationId(), hidden), customer));
		}
		expectNotFound(perform(get(FILE, library.organizationId(), library.internalPdf()), customer));
	}

	@Test
	void unpublishingOrMakingADocumentInternalHidesItAtOnce() throws Exception {
		var library = createLibrary();
		var agent = createMember(library.organizationId(), "AGENT");
		var customer = createMember(library.organizationId(), "CUSTOMER");

		update(library, library.sharedArticle(), "INTERNAL", "PUBLISHED");
		expectNotFound(perform(get(DOCUMENT, library.organizationId(), library.sharedArticle()), customer));
		perform(get(DOCUMENT, library.organizationId(), library.sharedArticle()), agent).andExpect(status().isOk());

		update(library, library.sharedArticle(), "SHARED_WITH_CUSTOMERS", "DRAFT");
		expectNotFound(perform(get(DOCUMENT, library.organizationId(), library.sharedArticle()), customer));
		expectNotFound(perform(get(DOCUMENT, library.organizationId(), library.sharedArticle()), agent));

		perform(get(DOCUMENTS, library.organizationId()), customer)
			.andExpect(jsonPath("$[*].id").value(containsInAnyOrder(library.sharedPdf().toString())));
	}

	@Test
	void nobodyReadsAnotherOrganizationsDocuments() throws Exception {
		var library = createLibrary();
		var beta = createOrganization();
		var betaOwner = createMember(beta, "OWNER");
		var betaCustomer = createMember(beta, "CUSTOMER");

		perform(get(DOCUMENTS, library.organizationId()), betaCustomer).andExpect(status().isNotFound());
		perform(get(DOCUMENT, library.organizationId(), library.sharedArticle()), betaCustomer)
			.andExpect(status().isNotFound());
		perform(get(FILE, library.organizationId(), library.sharedPdf()), betaOwner).andExpect(status().isNotFound());

		// Through their own organization, Beta's members ask for Alpha's published, shared ids.
		expectNotFound(perform(get(DOCUMENT, beta, library.sharedArticle()), betaCustomer));
		expectNotFound(perform(get(DOCUMENT, beta, library.sharedArticle()), betaOwner));
		expectNotFound(perform(get(FILE, beta, library.sharedPdf()), betaCustomer));
		perform(get(DOCUMENTS, beta), betaOwner).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		perform(get(DOCUMENTS, beta), betaCustomer).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void readingRequiresAnAuthenticatedSession() throws Exception {
		var library = createLibrary();

		mockMvc.perform(get(DOCUMENTS, library.organizationId())).andExpect(status().isUnauthorized());
		mockMvc.perform(get(FILE, library.organizationId(), library.sharedPdf())).andExpect(status().isUnauthorized());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	/** One organization with a document of each kind; drafts are never published. */
	private record Library(UUID organizationId, Member admin, UUID internalDraft, UUID sharedDraft,
			UUID internalArticle, UUID sharedArticle, UUID internalPdf, UUID sharedPdf) {
	}

	private Library createLibrary() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var internalDraft = article(alpha, admin, "Draft", "Not ready.", "INTERNAL");
		var sharedDraft = article(alpha, admin, "Shared draft", "Not ready either.", "SHARED_WITH_CUSTOMERS");
		var internalArticle = article(alpha, admin, "Escalation", "Internal procedure.", "INTERNAL");
		var sharedArticle = article(alpha, admin, "Reset a password", "How to reset your password.",
				"SHARED_WITH_CUSTOMERS");
		var internalPdf = pdf(alpha, admin, "runbook.pdf", INTERNAL_PDF, "INTERNAL");
		var sharedPdf = pdf(alpha, admin, "guide.pdf", SHARED_PDF, "SHARED_WITH_CUSTOMERS");
		var library = new Library(alpha, admin, internalDraft, sharedDraft, internalArticle, sharedArticle, internalPdf,
				sharedPdf);
		update(library, internalArticle, "INTERNAL", "PUBLISHED");
		update(library, sharedArticle, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		update(library, internalPdf, "INTERNAL", "PUBLISHED");
		update(library, sharedPdf, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		return library;
	}

	private UUID article(UUID organizationId, Member admin, String title, String body, String visibility)
			throws Exception {
		return idOf(perform(post(KNOWLEDGE + "/articles", organizationId).contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\": \"%s\", \"body\": \"%s\", \"visibility\": \"%s\"}".formatted(title, body, visibility)),
				admin).andExpect(status().isCreated()));
	}

	private UUID pdf(UUID organizationId, Member admin, String filename, byte[] content, String visibility)
			throws Exception {
		return idOf(perform(multipart(KNOWLEDGE + "/pdfs", organizationId)
			.file(new MockMultipartFile("file", filename, "application/pdf", content))
			.param("visibility", visibility), admin).andExpect(status().isCreated()));
	}

	/** Publishes or hides a document, keeping its title and text. */
	private void update(Library library, UUID documentId, String visibility, String publication) throws Exception {
		var current = perform(get(DOCUMENT, library.organizationId(), documentId), library.admin()).andReturn()
			.getResponse()
			.getContentAsString();
		String title = JsonPath.read(current, "$.title");
		String body = JsonPath.read(current, "$.body");
		var json = "{\"title\": \"%s\", \"body\": %s, \"visibility\": \"%s\", \"publicationStatus\": \"%s\"}".formatted(
				title, body == null ? "null" : "\"" + body + "\"", visibility, publication);
		perform(put(DOCUMENT, library.organizationId(), documentId).contentType(MediaType.APPLICATION_JSON).content(json),
				library.admin()).andExpect(status().isOk());
	}

	private byte[] download(UUID organizationId, UUID documentId, Member member) throws Exception {
		return perform(get(FILE, organizationId, documentId), member).andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
	}

	private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request, Member member) throws Exception {
		return mockMvc.perform(request.session(member.session()).with(csrf()));
	}

	private static UUID idOf(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
	}

	private static void expectNotFound(ResultActions result) throws Exception {
		result.andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("The document was not found."));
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
