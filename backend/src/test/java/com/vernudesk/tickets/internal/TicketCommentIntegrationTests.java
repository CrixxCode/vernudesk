package com.vernudesk.tickets.internal;

import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Public comments and internal notes through the API (VD-S2-04, VD-042): only on tickets the
 * member can read, internal notes only for staff, and a closed ticket accepts internal notes only.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TicketCommentIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String TICKETS = "/api/organizations/{organizationId}/tickets";
	private static final String STATUS = TICKETS + "/{ticketId}/status";
	private static final String COMMENTS = TICKETS + "/{ticketId}/comments";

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
	private TicketRepository tickets;

	@Autowired
	private TicketCommentRepository comments;

	// --- Conversation --------------------------------------------------------------------------

	@Test
	void customersSeeThePublicConversationAndStaffAlsoSeeInternalNotes() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var admin = createMember(alpha, "ADMIN");
		var ticket = createTicket(alpha, customer);

		var question = addComment(alpha, ticket, customer, "  The invoice is wrong.  ", "PUBLIC")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.ticketId").value(ticket.toString()))
			.andExpect(jsonPath("$.authorMembershipId").value(customer.membershipId().toString()))
			.andExpect(jsonPath("$.authorName").value("Member"))
			.andExpect(jsonPath("$.visibility").value("PUBLIC"))
			.andExpect(jsonPath("$.body").value("The invoice is wrong."))
			.andExpect(jsonPath("$.createdAt").exists());
		var note = addComment(alpha, ticket, agent, "Secret: billing bug #42", "INTERNAL")
			.andExpect(status().isCreated());
		var answer = addComment(alpha, ticket, admin, "We are fixing it.", "PUBLIC").andExpect(status().isCreated());

		perform(get(COMMENTS, alpha, ticket), customer, null)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id").value(contains(idOf(question).toString(), idOf(answer).toString())))
			.andExpect(content().string(not(containsString("Secret"))))
			.andExpect(content().string(not(containsString("INTERNAL"))));
		perform(get(COMMENTS, alpha, ticket), agent, null)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id").value(
					contains(idOf(question).toString(), idOf(note).toString(), idOf(answer).toString())))
			.andExpect(jsonPath("$[1].visibility").value("INTERNAL"));
	}

	@Test
	void customersCannotWriteInternalNotes() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);

		expectForbidden(addComment(alpha, ticket, customer, "Let me hide this.", "INTERNAL"));
		assertEquals(0, storedComments(alpha, ticket));
	}

	@Test
	void commentingNeverChangesTheStatus() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, customer);

		addComment(alpha, ticket, agent, "Looking into it.", "PUBLIC").andExpect(status().isCreated());
		perform(put(STATUS, alpha, ticket), agent, "{\"status\": \"RESOLVED\"}").andExpect(status().isOk());
		addComment(alpha, ticket, customer, "Still broken.", "PUBLIC").andExpect(status().isCreated());

		assertEquals(TicketStatus.RESOLVED, stored(alpha, ticket).getStatus());
	}

	@Test
	void invalidCommentsAreRejected() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));
		var invalidBodies = new String[] {
				"{\"body\": \"No visibility.\"}",
				"{\"body\": \"Unknown.\", \"visibility\": \"PRIVATE\"}",
				"{\"body\": \"   \", \"visibility\": \"PUBLIC\"}",
				"{\"visibility\": \"PUBLIC\"}",
				"{\"body\": \"%s\", \"visibility\": \"INTERNAL\"}".formatted("b".repeat(20_001)) };

		for (var body : invalidBodies) {
			perform(post(COMMENTS, alpha, ticket), agent, body)
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		}
		assertEquals(0, storedComments(alpha, ticket));
	}

	// --- Closed tickets ------------------------------------------------------------------------

	@Test
	void aClosedTicketAcceptsInternalNotesOnly() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, customer);
		addComment(alpha, ticket, agent, "Fixed.", "PUBLIC").andExpect(status().isCreated());
		perform(put(STATUS, alpha, ticket), agent, "{\"status\": \"RESOLVED\"}").andExpect(status().isOk());
		perform(put(STATUS, alpha, ticket), agent, "{\"status\": \"CLOSED\"}").andExpect(status().isOk());

		for (var author : new Member[] { customer, agent }) {
			addComment(alpha, ticket, author, "One more thing.", "PUBLIC")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("Only internal notes can be added to a closed ticket."));
		}
		addComment(alpha, ticket, agent, "Customer called again; see the new ticket.", "INTERNAL")
			.andExpect(status().isCreated());

		assertEquals(TicketStatus.CLOSED, stored(alpha, ticket).getStatus());
		perform(get(COMMENTS, alpha, ticket), customer, null)
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].body").value("Fixed."));
		perform(get(COMMENTS, alpha, ticket), agent, null).andExpect(jsonPath("$", hasSize(2)));
	}

	// --- Access to the ticket ------------------------------------------------------------------

	@Test
	void anotherCustomersTicketLooksLikeAMissingOne() throws Exception {
		var alpha = createOrganization();
		var owner = createMember(alpha, "CUSTOMER");
		var curious = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, owner);
		addComment(alpha, ticket, owner, "My private problem.", "PUBLIC").andExpect(status().isCreated());

		expectTicketNotFound(perform(get(COMMENTS, alpha, ticket), curious, null));
		expectTicketNotFound(addComment(alpha, ticket, curious, "Me too!", "PUBLIC"));
		expectTicketNotFound(perform(get(COMMENTS, alpha, UUID.randomUUID()), curious, null));
		assertEquals(1, storedComments(alpha, ticket));
	}

	@Test
	void nobodyReachesTheCommentsOfAnotherOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);
		addComment(alpha, ticket, customer, "Alpha only.", "PUBLIC").andExpect(status().isCreated());
		var betaOwner = createMember(beta, "OWNER");

		// Through Alpha's path: not a member there.
		expectOrganizationNotFound(perform(get(COMMENTS, alpha, ticket), betaOwner, null));
		expectOrganizationNotFound(addComment(alpha, ticket, betaOwner, "Hello from Beta.", "INTERNAL"));
		// Through Beta's own path: the ticket is not there.
		expectTicketNotFound(perform(get(COMMENTS, beta, ticket), betaOwner, null));
		expectTicketNotFound(addComment(beta, ticket, betaOwner, "Hello from Beta.", "PUBLIC"));
		expectTicketNotFound(addComment(beta, ticket, betaOwner, "Hello from Beta.", "INTERNAL"));

		assertEquals(1, storedComments(alpha, ticket));
	}

	@Test
	void requiresAnAuthenticatedSessionAndACsrfToken() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var ticket = createTicket(alpha, customer);

		mockMvc.perform(get(COMMENTS, alpha, ticket)).andExpect(status().isUnauthorized());
		mockMvc.perform(post(COMMENTS, alpha, ticket).session(customer.session())
			.contentType(MediaType.APPLICATION_JSON)
			.content(commentJson("No CSRF.", "PUBLIC"))).andExpect(status().isForbidden());
		assertEquals(0, storedComments(alpha, ticket));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	private static String commentJson(String body, String visibility) {
		return "{\"body\": \"%s\", \"visibility\": \"%s\"}".formatted(body, visibility);
	}

	private ResultActions addComment(UUID organizationId, UUID ticketId, Member author, String body, String visibility)
			throws Exception {
		return perform(post(COMMENTS, organizationId, ticketId), author, commentJson(body, visibility));
	}

	private ResultActions perform(MockHttpServletRequestBuilder request, Member member, String body) throws Exception {
		request.session(member.session()).with(csrf());
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return mockMvc.perform(request);
	}

	private static UUID idOf(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
	}

	private void expectForbidden(ResultActions result) throws Exception {
		result.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private void expectTicketNotFound(ResultActions result) throws Exception {
		result.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("The ticket was not found."));
	}

	private void expectOrganizationNotFound(ResultActions result) throws Exception {
		result.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("The organization was not found."));
	}

	private UUID createTicket(UUID organizationId, Member requester) throws Exception {
		return idOf(perform(post(TICKETS, organizationId), requester,
				"{\"subject\": \"Help\", \"description\": \"Something is broken.\"}")
			.andExpect(status().isCreated()));
	}

	private Ticket stored(UUID organizationId, UUID ticketId) {
		return inOrganization(organizationId, () -> tickets.findById(ticketId).orElseThrow());
	}

	private int storedComments(UUID organizationId, UUID ticketId) {
		return inOrganization(organizationId,
				() -> comments.findByOrganizationIdAndTicketIdOrderByCreatedAt(organizationId, ticketId).size());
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
