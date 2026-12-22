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
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Create, list and read tickets through the API (VD-S2-02): the requester is always the signed-in
 * member, customers only reach their own tickets and nobody reaches another organization's.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TicketApiIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String TICKETS = "/api/organizations/{organizationId}/tickets";
	private static final String TICKET = "/api/organizations/{organizationId}/tickets/{ticketId}";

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

	// --- Create --------------------------------------------------------------------------------

	@Test
	void customerCreatesATicketAsItsRequester() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");

		var id = idOf(createTicket(alpha, customer.session(), """
				{"subject": "  Cannot sign in  ", "description": " The page keeps loading. "}""")
			.andExpect(jsonPath("$.subject").value("Cannot sign in"))
			.andExpect(jsonPath("$.description").value("The page keeps loading."))
			.andExpect(jsonPath("$.status").value("NEW"))
			.andExpect(jsonPath("$.priority").value("MEDIUM"))
			.andExpect(jsonPath("$.requesterMembershipId").value(customer.membershipId().toString()))
			.andExpect(jsonPath("$.requesterName").value("Member"))
			.andExpect(jsonPath("$.assigneeMembershipId").value(nullValue()))
			.andExpect(jsonPath("$.assigneeName").value(nullValue()))
			.andExpect(jsonPath("$.createdAt").exists()));

		var saved = inOrganization(alpha, () -> tickets.findById(id).orElseThrow());
		assertEquals(7, saved.getId().version());
		assertEquals(alpha, saved.getOrganizationId());
		assertEquals(customer.membershipId(), saved.getRequesterMembershipId());
	}

	@Test
	void onlyMembersWithTicketsUpdateChooseThePriority() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");

		expectForbidden(mockMvc.perform(post(TICKETS, alpha).session(customer.session()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"subject\": \"Urgent\", \"description\": \"Please hurry.\", \"priority\": \"HIGH\"}")));
		createTicket(alpha, agent.session(),
				"{\"subject\": \"Outage\", \"description\": \"Reported by phone.\", \"priority\": \"HIGH\"}")
			.andExpect(jsonPath("$.priority").value("HIGH"))
			.andExpect(jsonPath("$.requesterMembershipId").value(agent.membershipId().toString()));

		assertEquals(1, inOrganization(alpha, () -> tickets.findByOrganizationIdOrderByCreatedAtDesc(alpha)).size(),
				"the refused request created nothing");
	}

	@Test
	void invalidTicketsAreRejected() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var invalidBodies = new String[] {
				"{\"subject\": \"   \", \"description\": \"Something.\"}",
				"{\"description\": \"No subject.\"}",
				"{\"subject\": \"%s\", \"description\": \"Too long a subject.\"}".formatted("s".repeat(201)),
				"{\"subject\": \"No description\", \"description\": \"\"}",
				"{\"subject\": \"Long\", \"description\": \"%s\"}".formatted("d".repeat(20_001)),
				"{\"subject\": \"Urgent\", \"description\": \"Out of the MVP.\", \"priority\": \"URGENT\"}",
				"not json" };

		for (var body : invalidBodies) {
			mockMvc.perform(post(TICKETS, alpha).session(agent.session()).with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		}
		assertEquals(0, inOrganization(alpha, () -> tickets.findByOrganizationIdOrderByCreatedAtDesc(alpha)).size());
	}

	@Test
	void identifiersSentByTheClientAreIgnored() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var other = createMember(alpha, "CUSTOMER");

		createTicket(alpha, customer.session(), """
				{"subject": "Mine", "description": "Created by me.", "requesterMembershipId": "%s",
				 "organizationId": "%s", "status": "CLOSED", "assigneeMembershipId": "%s"}"""
			.formatted(other.membershipId(), UUID.randomUUID(), other.membershipId()))
			.andExpect(jsonPath("$.requesterMembershipId").value(customer.membershipId().toString()))
			.andExpect(jsonPath("$.status").value("NEW"))
			.andExpect(jsonPath("$.assigneeMembershipId").value(nullValue()));
	}

	@Test
	void nobodyCreatesTicketsInAnotherOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var owner = createMember(alpha, "OWNER");
		createMember(beta, "OWNER");

		expectNotFound(mockMvc.perform(post(TICKETS, beta).session(owner.session()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"subject\": \"Foreign\", \"description\": \"Should not exist.\"}")));
		assertEquals(0, inOrganization(beta, () -> tickets.findByOrganizationIdOrderByCreatedAtDesc(beta)).size());
	}

	// --- List ----------------------------------------------------------------------------------

	@Test
	void customersListOnlyTheirOwnTicketsAndStaffListTheWholeOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var firstCustomer = createMember(alpha, "CUSTOMER");
		var secondCustomer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var betaCustomer = createMember(beta, "CUSTOMER");
		var older = idOf(createTicket(alpha, firstCustomer.session(), ticketJson("First, older")));
		var newer = idOf(createTicket(alpha, firstCustomer.session(), ticketJson("First, newer")));
		var second = idOf(createTicket(alpha, secondCustomer.session(), ticketJson("Second")));
		idOf(createTicket(beta, betaCustomer.session(), ticketJson("Beta")));

		mockMvc.perform(get(TICKETS, alpha).session(firstCustomer.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*].id").value(contains(newer.toString(), older.toString())))
			.andExpect(jsonPath("$.items[0].description").doesNotExist())
			.andExpect(jsonPath("$.items[0].requesterName").value("Member"))
			.andExpect(jsonPath("$.totalItems").value(2));
		mockMvc.perform(get(TICKETS, alpha).session(secondCustomer.session()))
			.andExpect(jsonPath("$.items[*].id").value(contains(second.toString())));
		mockMvc.perform(get(TICKETS, alpha).session(agent.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(3)))
			.andExpect(jsonPath("$.items[*].id")
				.value(containsInAnyOrder(older.toString(), newer.toString(), second.toString())));
	}

	@Test
	void staffNeverListAnotherOrganizationsTickets() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaOwner = createMember(alpha, "OWNER");
		var betaCustomer = createMember(beta, "CUSTOMER");
		createTicket(beta, betaCustomer.session(), ticketJson("Beta only"));

		mockMvc.perform(get(TICKETS, alpha).session(alphaOwner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)))
			.andExpect(jsonPath("$.totalItems").value(0));
		expectNotFound(mockMvc.perform(get(TICKETS, beta).session(alphaOwner.session())));
		expectNotFound(mockMvc.perform(get(TICKETS, beta).param("q", "Beta").session(alphaOwner.session())));
	}

	@Test
	void permissionsAreNotCarriedAcrossOrganizations() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var account = createAccount();
		var asOwner = addMembership(alpha, account, "OWNER");
		var asCustomer = addMembership(beta, account, "CUSTOMER");
		var betaOther = createMember(beta, "CUSTOMER");
		var session = signIn(account);
		var own = idOf(createTicket(beta, session, ticketJson("Mine in Beta")));
		var foreign = idOf(createTicket(beta, betaOther.session(), ticketJson("Someone else's in Beta")));

		mockMvc.perform(get(TICKETS, beta).session(session))
			.andExpect(jsonPath("$.items[*].id").value(contains(own.toString())))
			.andExpect(jsonPath("$.items[0].requesterMembershipId").value(asCustomer.toString()));
		expectTicketNotFound(mockMvc.perform(get(TICKET, beta, foreign).session(session)));
		assertEquals(asOwner, membershipOf(alpha, account));
	}

	@Test
	void listsArePagedNewestFirstWithTheTotals() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var first = idOf(createTicket(alpha, customer.session(), ticketJson("First")));
		var second = idOf(createTicket(alpha, customer.session(), ticketJson("Second")));
		var third = idOf(createTicket(alpha, customer.session(), ticketJson("Third")));

		mockMvc.perform(get(TICKETS, alpha).param("size", "2").session(agent.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*].id").value(contains(third.toString(), second.toString())))
			.andExpect(jsonPath("$.page").value(0))
			.andExpect(jsonPath("$.size").value(2))
			.andExpect(jsonPath("$.totalItems").value(3))
			.andExpect(jsonPath("$.totalPages").value(2));
		mockMvc.perform(get(TICKETS, alpha).param("size", "2").param("page", "1").session(agent.session()))
			.andExpect(jsonPath("$.items[*].id").value(contains(first.toString())));
		mockMvc.perform(get(TICKETS, alpha).param("size", "2").param("page", "5").session(agent.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)))
			.andExpect(jsonPath("$.totalItems").value(3));
		mockMvc.perform(get(TICKETS, alpha).session(agent.session()))
			.andExpect(jsonPath("$.size").value(25));
	}

	@Test
	void staffFilterByStatusAndAssignee() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var otherAgent = createMember(alpha, "AGENT");
		var fresh = idOf(createTicket(alpha, customer.session(), ticketJson("Fresh")));
		var mine = idOf(createTicket(alpha, customer.session(), ticketJson("Mine in progress")));
		var theirs = idOf(createTicket(alpha, customer.session(), ticketJson("Theirs resolved")));
		var closed = idOf(createTicket(alpha, customer.session(), ticketJson("Closed one")));
		setStatusAndAssignee(alpha, mine, "IN_PROGRESS", agent.membershipId());
		setStatusAndAssignee(alpha, theirs, "RESOLVED", otherAgent.membershipId());
		setStatusAndAssignee(alpha, closed, "CLOSED", agent.membershipId());

		expectIds(alpha, agent, "status=OPEN", mine, fresh);
		expectIds(alpha, agent, "status=RESOLVED", theirs);
		expectIds(alpha, agent, "status=ALL", closed, theirs, mine, fresh);
		expectIds(alpha, agent, "assignee=ME", closed, mine);
		expectIds(alpha, agent, "assignee=UNASSIGNED", fresh);
		expectIds(alpha, agent, "status=OPEN&assignee=ME", mine);
		expectIds(alpha, otherAgent, "assignee=ME", theirs);
	}

	@Test
	void searchMatchesTheSubjectIgnoringCaseAndTakesWildcardsLiterally() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var invoice = idOf(createTicket(alpha, customer.session(), ticketJson("Invoice PDF is empty")));
		var discount = idOf(createTicket(alpha, customer.session(), ticketJson("Discount of 100% not applied")));
		idOf(createTicket(alpha, customer.session(), ticketJson("Discount of 1000 points")));
		var underscore = idOf(createTicket(alpha, customer.session(), ticketJson("Field user_name is blank")));

		expectIds(alpha, agent, "q=invoice", invoice);
		expectIds(alpha, agent, "q=  PDF  ", invoice);
		expectIds(alpha, agent, "q=100%", discount);
		expectIds(alpha, agent, "q=user_", underscore);
		expectIds(alpha, agent, "q=Details");
	}

	@Test
	void customersFilterOnlyTheirOwnTickets() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var otherCustomer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var own = idOf(createTicket(alpha, customer.session(), ticketJson("Printer offline")));
		var foreign = idOf(createTicket(alpha, otherCustomer.session(), ticketJson("Printer jammed")));
		setStatusAndAssignee(alpha, foreign, "NEW", agent.membershipId());

		expectIds(alpha, customer, "q=printer", own);
		expectIds(alpha, customer, "status=ALL&assignee=ANYONE", own);
		expectIds(alpha, customer, "assignee=UNASSIGNED", own);
		expectIds(alpha, otherCustomer, "assignee=UNASSIGNED");
		expectIds(alpha, otherCustomer, "assignee=ME");
	}

	@Test
	void invalidListParametersAreRejectedWithOneMessage() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var detail = "Invalid list parameters: status is ALL, OPEN, NEW, IN_PROGRESS, RESOLVED or CLOSED; assignee is "
				+ "ANYONE, ME or UNASSIGNED; q has at most 200 characters; page is 0 or more; size is between 1 and 100.";

		for (var query : new String[] { "status=open", "status=REOPENED", "assignee=me", "assignee=someone", "page=-1",
				"page=one", "size=0", "size=101", "size=2.5", "q=" + "x".repeat(201) }) {
			mockMvc.perform(withQuery(get(TICKETS, alpha), query).session(agent.session()))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value(detail));
		}
		mockMvc.perform(withQuery(get(TICKETS, alpha), "q=" + "x".repeat(200) + "&size=100").session(agent.session()))
			.andExpect(status().isOk());
	}

	// --- Read ----------------------------------------------------------------------------------

	@Test
	void requesterAndStaffReadTheTicket() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var admin = createMember(alpha, "ADMIN");
		var id = idOf(createTicket(alpha, customer.session(),
				"{\"subject\": \"Invoice\", \"description\": \"Wrong amount.\"}"));

		for (var session : new MockHttpSession[] { customer.session(), admin.session() }) {
			mockMvc.perform(get(TICKET, alpha, id).session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id.toString()))
				.andExpect(jsonPath("$.description").value("Wrong amount."))
				.andExpect(jsonPath("$.requesterMembershipId").value(customer.membershipId().toString()));
		}
	}

	@Test
	void anotherCustomersTicketLooksLikeAMissingOne() throws Exception {
		var alpha = createOrganization();
		var owner = createMember(alpha, "CUSTOMER");
		var curious = createMember(alpha, "CUSTOMER");
		var id = idOf(createTicket(alpha, owner.session(), ticketJson("Private")));

		var foreignDetail = detailOf(expectTicketNotFound(mockMvc.perform(get(TICKET, alpha, id)
			.session(curious.session()))));
		var missingDetail = detailOf(expectTicketNotFound(mockMvc.perform(get(TICKET, alpha, UUID.randomUUID())
			.session(curious.session()))));

		assertEquals(missingDetail, foreignDetail);
	}

	@Test
	void nobodyReadsATicketOfAnotherOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaCustomer = createMember(alpha, "CUSTOMER");
		var betaAgent = createMember(beta, "AGENT");
		var id = idOf(createTicket(alpha, alphaCustomer.session(), ticketJson("Alpha only")));

		// Through the other organization's path: not a member there.
		expectNotFound(mockMvc.perform(get(TICKET, alpha, id).session(betaAgent.session())));
		// Through the agent's own organization: the ticket is not there.
		expectTicketNotFound(mockMvc.perform(get(TICKET, beta, id).session(betaAgent.session())));
	}

	// --- Session and CSRF ----------------------------------------------------------------------

	@Test
	void requiresAnAuthenticatedSessionAndACsrfToken() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");

		mockMvc.perform(get(TICKETS, alpha)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(TICKET, alpha, UUID.randomUUID())).andExpect(status().isUnauthorized());
		mockMvc.perform(post(TICKETS, alpha).session(customer.session())
			.contentType(MediaType.APPLICATION_JSON)
			.content(ticketJson("No CSRF")))
			.andExpect(status().isForbidden());
		assertEquals(0, inOrganization(alpha, () -> tickets.findByOrganizationIdOrderByCreatedAtDesc(alpha)).size());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	private record Account(UUID id, String email) {
	}

	private void expectIds(UUID organizationId, Member member, String query, UUID... expected) throws Exception {
		var ids = java.util.Arrays.stream(expected).map(UUID::toString).toArray(String[]::new);
		mockMvc.perform(withQuery(get(TICKETS, organizationId), query).session(member.session()))
			.andExpect(status().isOk())
			.andExpect(ids.length == 0 ? jsonPath("$.items", hasSize(0)) : jsonPath("$.items[*].id").value(contains(ids)))
			.andExpect(jsonPath("$.totalItems").value(expected.length));
	}

	/** Adds {@code name=value&...} as request parameters, unencoded, so the values reach the API as written. */
	private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder withQuery(
			org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String query) {
		for (var pair : query.split("&")) {
			var separator = pair.indexOf('=');
			request.param(pair.substring(0, separator), pair.substring(separator + 1));
		}
		return request;
	}

	/** Test setup only: the API reaches these states through the guided workflow (VD-041). */
	private void setStatusAndAssignee(UUID organizationId, UUID ticketId, String status, UUID assigneeMembershipId) {
		inOrganization(organizationId, () -> jdbcTemplate.update(
				"UPDATE tickets.tickets SET status = ?, assignee_membership_id = ? WHERE organization_id = ? AND id = ?",
				status, assigneeMembershipId, organizationId, ticketId));
	}

	private static String ticketJson(String subject) {
		return "{\"subject\": \"%s\", \"description\": \"Details of %s.\"}".formatted(subject, subject);
	}

	private ResultActions createTicket(UUID organizationId, MockHttpSession session, String body) throws Exception {
		return mockMvc.perform(post(TICKETS, organizationId).session(session).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isCreated());
	}

	private static UUID idOf(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
	}

	private static String detailOf(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.detail");
	}

	private ResultActions expectNotFound(ResultActions result) throws Exception {
		return result.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("The organization was not found."));
	}

	private ResultActions expectTicketNotFound(ResultActions result) throws Exception {
		return result.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("The ticket was not found."));
	}

	private ResultActions expectForbidden(ResultActions result) throws Exception {
		return result.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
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

	private Account createAccount() {
		var email = "member-" + UUID.randomUUID() + "@example.com";
		var id = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				email, "Member");
		jdbcTemplate.update("INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, ?)", id,
				passwordEncoder.encode(PASSWORD));
		return new Account(id, email);
	}

	private UUID addMembership(UUID organizationId, Account account, String role) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, ?) RETURNING id""", UUID.class, organizationId, account.id(), role));
	}

	private UUID membershipOf(UUID organizationId, Account account) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				SELECT id FROM organizations.organization_memberships
				WHERE organization_id = ? AND user_id = ?""", UUID.class, organizationId, account.id()));
	}

	private Member createMember(UUID organizationId, String role) throws Exception {
		var account = createAccount();
		var membershipId = addMembership(organizationId, account, role);
		return new Member(membershipId, signIn(account));
	}

	private MockHttpSession signIn(Account account) throws Exception {
		var result = mockMvc.perform(post("/api/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(account.email(), PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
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
