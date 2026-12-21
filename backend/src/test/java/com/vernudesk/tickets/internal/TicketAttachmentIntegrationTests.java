package com.vernudesk.tickets.internal;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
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
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Upload, list and download of ticket attachments through the API (VD-S2-05, ADR-0009): only on
 * tickets the member can read, attachments of internal notes only for staff, validated files only,
 * and downloads always authorized by the backend and sent as attachments.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TicketAttachmentIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String TICKETS = "/api/organizations/{organizationId}/tickets";
	private static final String COMMENTS = TICKETS + "/{ticketId}/comments";
	private static final String STATUS = TICKETS + "/{ticketId}/status";
	private static final String ATTACHMENTS = TICKETS + "/{ticketId}/attachments";
	private static final String CONTENT = ATTACHMENTS + "/{attachmentId}/content";

	private static final byte[] PDF = AttachmentFileTests.PDF;
	private static final byte[] PNG = AttachmentFileTests.PNG;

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
	private TicketAttachmentRepository attachments;

	// --- Upload and download -------------------------------------------------------------------

	@Test
	void theRequesterAttachesFilesToTheTicketAndStaffDownloadThem() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, customer);

		var uploaded = upload(alpha, ticket, customer, null, file("report.pdf", PDF), file("screen.png", PNG))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].filename").value("report.pdf"))
			.andExpect(jsonPath("$[0].contentType").value("application/pdf"))
			.andExpect(jsonPath("$[0].sizeBytes").value(PDF.length))
			.andExpect(jsonPath("$[0].visibility").value("PUBLIC"))
			.andExpect(jsonPath("$[0].commentId").doesNotExist())
			.andExpect(jsonPath("$[0].uploaderMembershipId").value(customer.membershipId().toString()))
			.andExpect(jsonPath("$[0].uploaderName").value("Member"))
			.andExpect(jsonPath("$[1].contentType").value("image/png"))
			.andExpect(content().string(not(containsString("storage"))))
			.andReturn();
		var pdfId = UUID.fromString(JsonPath.read(uploaded.getResponse().getContentAsString(), "$[0].id"));

		var download = perform(get(CONTENT, alpha, ticket, pdfId), agent)
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
			.andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, PDF.length))
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
					"attachment; filename=\"report.pdf\"; filename*=UTF-8''report.pdf"))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
			.andReturn();
		assertArrayEquals(PDF, download.getResponse().getContentAsByteArray());
		perform(get(CONTENT, alpha, ticket, pdfId), customer).andExpect(status().isOk());

		var stored = inOrganization(alpha, () -> attachments.findById(pdfId).orElseThrow());
		assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(PDF), stored.getSha256());
		assertEquals(2, storedFiles(alpha));
		perform(get(ATTACHMENTS, alpha, ticket), customer)
			.andExpect(jsonPath("$[*].filename").value(contains("report.pdf", "screen.png")))
			.andExpect(jsonPath("$[*].uploaderName").value(contains("Member", "Member")));
	}

	@Test
	void nonAsciiFilenamesAreEncodedInTheDownloadHeader() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);
		var id = idOfFirst(upload(alpha, ticket, customer, null, file("factura ñ \"1\".pdf", PDF))
			.andExpect(status().isCreated()));

		perform(get(CONTENT, alpha, ticket, id), customer)
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment;")))
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
					containsString("filename*=UTF-8''factura%20%C3%B1%20%221%22.pdf")));
	}

	// --- Internal notes ------------------------------------------------------------------------

	@Test
	void attachmentsOfInternalNotesAreHiddenFromCustomers() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, customer);
		var note = createComment(alpha, ticket, agent, "INTERNAL");
		var reply = createComment(alpha, ticket, agent, "PUBLIC");

		var ofTicket = idOfFirst(upload(alpha, ticket, customer, null, file("problem.png", PNG))
			.andExpect(status().isCreated()));
		var ofNote = idOfFirst(upload(alpha, ticket, agent, note, file("secret.txt", text("internal only")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$[0].visibility").value("INTERNAL"))
			.andExpect(jsonPath("$[0].commentId").value(note.toString())));
		var ofReply = idOfFirst(upload(alpha, ticket, agent, reply, file("fix.pdf", PDF))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$[0].visibility").value("PUBLIC")));

		perform(get(ATTACHMENTS, alpha, ticket), customer)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id").value(contains(ofTicket.toString(), ofReply.toString())))
			.andExpect(content().string(not(containsString("secret.txt"))));
		perform(get(ATTACHMENTS, alpha, ticket), agent)
			.andExpect(jsonPath("$[*].id").value(containsInAnyOrder(ofTicket.toString(), ofNote.toString(),
					ofReply.toString())));

		var hidden = detailOf(expectNotFound(perform(get(CONTENT, alpha, ticket, ofNote), customer),
				"The attachment was not found."));
		var missing = detailOf(expectNotFound(perform(get(CONTENT, alpha, ticket, UUID.randomUUID()), customer),
				"The attachment was not found."));
		assertEquals(missing, hidden);
		perform(get(CONTENT, alpha, ticket, ofNote), agent)
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/plain"));
	}

	@Test
	void onlyTheAuthorAttachesFilesToAComment() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var admin = createMember(alpha, "ADMIN");
		var ticket = createTicket(alpha, customer);
		var otherTicket = createTicket(alpha, customer);
		var agentReply = createComment(alpha, ticket, agent, "PUBLIC");
		var agentNote = createComment(alpha, ticket, agent, "INTERNAL");
		var ownCommentOnOtherTicket = createComment(alpha, otherTicket, customer, "PUBLIC");

		for (var commentId : new UUID[] { agentReply, agentNote, ownCommentOnOtherTicket, UUID.randomUUID() }) {
			expectNotFound(upload(alpha, ticket, customer, commentId, file("a.pdf", PDF)), "The comment was not found.");
		}
		expectNotFound(upload(alpha, ticket, admin, agentNote, file("a.pdf", PDF)), "The comment was not found.");

		assertEquals(0, storedRows(alpha, ticket));
		assertEquals(0, storedFiles(alpha));
	}

	// --- Validation ----------------------------------------------------------------------------

	@Test
	void aRequestIsRefusedAsAWholeWhenAnyFileIsNotAllowed() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);

		expectBadRequest(upload(alpha, ticket, customer, null, file("report.pdf", PDF),
				file("invoice.pdf", text("<html><script>alert(1)</script></html>"))));
		expectBadRequest(upload(alpha, ticket, customer, null, file("logo.svg", text("<svg/>"))));
		expectBadRequest(upload(alpha, ticket, customer, null, file("empty.txt", new byte[0])));
		expectBadRequest(upload(alpha, ticket, customer, null, file("a.pdf", PDF), file("b.pdf", PDF),
				file("c.pdf", PDF), file("d.pdf", PDF), file("e.pdf", PDF), file("f.pdf", PDF)));
		upload(alpha, ticket, customer, null, file("huge.pdf", Arrays.copyOf(PDF, 10 * 1024 * 1024 + 1)))
			.andExpect(status().isPayloadTooLarge())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		perform(multipart(ATTACHMENTS, alpha, ticket), customer).andExpect(status().isBadRequest());

		assertEquals(0, storedRows(alpha, ticket));
		assertEquals(0, storedFiles(alpha));
		upload(alpha, ticket, customer, null, file("a.pdf", PDF), file("b.pdf", PDF), file("c.pdf", PDF),
				file("d.pdf", PDF), file("e.pdf", PDF))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$", hasSize(5)));
	}

	@Test
	void pathsInTheFilenameAreRemoved() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);

		upload(alpha, ticket, customer, null, file("../../../etc/report.pdf", PDF))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$[0].filename").value("report.pdf"));
		assertEquals(1, storedFiles(alpha));
	}

	// --- Closed tickets ------------------------------------------------------------------------

	@Test
	void aClosedTicketAcceptsFilesOnInternalNotesOnly() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, customer);
		var reply = createComment(alpha, ticket, agent, "PUBLIC");
		var note = createComment(alpha, ticket, agent, "INTERNAL");
		perform(put(STATUS, alpha, ticket).contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"RESOLVED\"}"),
				agent).andExpect(status().isOk());
		perform(put(STATUS, alpha, ticket).contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"CLOSED\"}"),
				agent).andExpect(status().isOk());

		var closedProblem = "On a closed ticket, files can only be attached to internal notes.";
		expectConflict(upload(alpha, ticket, customer, null, file("late.pdf", PDF)), closedProblem);
		expectConflict(upload(alpha, ticket, agent, reply, file("late.pdf", PDF)), closedProblem);
		upload(alpha, ticket, agent, note, file("follow-up.pdf", PDF)).andExpect(status().isCreated());

		assertEquals(1, storedRows(alpha, ticket));
	}

	// --- Access to the ticket ------------------------------------------------------------------

	@Test
	void anotherCustomersTicketLooksLikeAMissingOne() throws Exception {
		var alpha = createOrganization();
		var owner = createMember(alpha, "CUSTOMER");
		var curious = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, owner);
		var id = idOfFirst(upload(alpha, ticket, owner, null, file("private.pdf", PDF)).andExpect(status().isCreated()));

		expectNotFound(upload(alpha, ticket, curious, null, file("mine.pdf", PDF)), "The ticket was not found.");
		expectNotFound(perform(get(ATTACHMENTS, alpha, ticket), curious), "The ticket was not found.");
		expectNotFound(perform(get(CONTENT, alpha, ticket, id), curious), "The ticket was not found.");
		assertEquals(1, storedRows(alpha, ticket));
	}

	@Test
	void nobodyReachesTheAttachmentsOfAnotherOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);
		var id = idOfFirst(upload(alpha, ticket, customer, null, file("alpha.pdf", PDF)).andExpect(status().isCreated()));
		var betaOwner = createMember(beta, "OWNER");

		// Through Alpha's path: not a member there.
		expectNotFound(perform(get(CONTENT, alpha, ticket, id), betaOwner), "The organization was not found.");
		expectNotFound(perform(get(ATTACHMENTS, alpha, ticket), betaOwner), "The organization was not found.");
		expectNotFound(upload(alpha, ticket, betaOwner, null, file("beta.pdf", PDF)), "The organization was not found.");
		// Through Beta's own path: the ticket is not there.
		expectNotFound(perform(get(CONTENT, beta, ticket, id), betaOwner), "The ticket was not found.");
		expectNotFound(upload(beta, ticket, betaOwner, null, file("beta.pdf", PDF)), "The ticket was not found.");

		assertEquals(1, storedRows(alpha, ticket));
		assertEquals(0, storedFiles(beta));
	}

	@Test
	void requiresAnAuthenticatedSessionAndACsrfToken() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);
		var id = idOfFirst(upload(alpha, ticket, customer, null, file("a.pdf", PDF)).andExpect(status().isCreated()));

		mockMvc.perform(get(CONTENT, alpha, ticket, id)).andExpect(status().isUnauthorized());
		mockMvc.perform(multipart(ATTACHMENTS, alpha, ticket).file(file("b.pdf", PDF)).session(customer.session()))
			.andExpect(status().isForbidden());
		assertEquals(1, storedRows(alpha, ticket));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	private static MockMultipartFile file(String filename, byte[] content) {
		return new MockMultipartFile("files", filename, "application/octet-stream", content);
	}

	private static byte[] text(String value) {
		return value.getBytes(StandardCharsets.UTF_8);
	}

	private ResultActions upload(UUID organizationId, UUID ticketId, Member member, UUID commentId,
			MockMultipartFile... files) throws Exception {
		MockMultipartHttpServletRequestBuilder request = multipart(ATTACHMENTS, organizationId, ticketId);
		for (var file : files) {
			request.file(file);
		}
		if (commentId != null) {
			request.param("commentId", commentId.toString());
		}
		return perform(request, member);
	}

	private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request, Member member) throws Exception {
		return mockMvc.perform(request.session(member.session()).with(csrf()));
	}

	private static UUID idOfFirst(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$[0].id"));
	}

	private static String detailOf(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.detail");
	}

	private static ResultActions expectNotFound(ResultActions result, String detail) throws Exception {
		return result.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value(detail));
	}

	private static void expectBadRequest(ResultActions result) throws Exception {
		result.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private static void expectConflict(ResultActions result, String detail) throws Exception {
		result.andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(detail));
	}

	private UUID createTicket(UUID organizationId, Member requester) throws Exception {
		var result = perform(post(TICKETS, organizationId).contentType(MediaType.APPLICATION_JSON)
			.content("{\"subject\": \"Help\", \"description\": \"Something is broken.\"}"), requester)
			.andExpect(status().isCreated())
			.andReturn();
		return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
	}

	private UUID createComment(UUID organizationId, UUID ticketId, Member author, String visibility) throws Exception {
		var result = perform(post(COMMENTS, organizationId, ticketId).contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\": \"A comment.\", \"visibility\": \"%s\"}".formatted(visibility)), author)
			.andExpect(status().isCreated())
			.andReturn();
		return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
	}

	private int storedRows(UUID organizationId, UUID ticketId) {
		return inOrganization(organizationId,
				() -> attachments.findByOrganizationIdAndTicketIdOrderByCreatedAt(organizationId, ticketId).size());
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
