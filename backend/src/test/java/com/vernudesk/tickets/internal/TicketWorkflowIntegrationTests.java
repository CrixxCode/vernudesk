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

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Assignment, status transitions and priority changes through the API (VD-S2-03, VD-041): only
 * staff with the permission act, only on their organization's tickets, only along the life cycle,
 * and only towards staff of the same organization.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TicketWorkflowIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String TICKETS = "/api/organizations/{organizationId}/tickets";
	private static final String ASSIGNEE = TICKETS + "/{ticketId}/assignee";
	private static final String STATUS = TICKETS + "/{ticketId}/status";
	private static final String PRIORITY = TICKETS + "/{ticketId}/priority";
	private static final String INVALID_ASSIGNEE = "The assignee must be an active agent, administrator or owner of this organization.";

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

	// --- Assignment ----------------------------------------------------------------------------

	@Test
	void staffAssignToAnyActiveStaffMemberOfTheOrganizationWithoutChangingTheStatus() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var admin = createMember(alpha, "ADMIN");
		var owner = createMember(alpha, "OWNER");
		var ticket = createTicket(alpha, customer);

		for (var assignee : new Member[] { agent, admin, owner, agent }) {
			perform(put(ASSIGNEE, alpha, ticket), agent, membershipJson(assignee.membershipId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assigneeMembershipId").value(assignee.membershipId().toString()))
				.andExpect(jsonPath("$.assigneeName").value("Member"))
				.andExpect(jsonPath("$.status").value("NEW"));
		}
		assertEquals(agent.membershipId(), stored(alpha, ticket).getAssigneeMembershipId());

		perform(delete(ASSIGNEE, alpha, ticket), admin, null)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.assigneeMembershipId").value(nullValue()));
		perform(delete(ASSIGNEE, alpha, ticket), admin, null).andExpect(status().isOk());
		assertNull(stored(alpha, ticket).getAssigneeMembershipId());
	}

	@Test
	void onlyActiveStaffOfTheSameOrganizationCanBeAssigned() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var otherCustomer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var disabledAgent = createMember(alpha, "AGENT");
		disable(alpha, disabledAgent.membershipId());
		var betaAgent = createMember(beta, "AGENT");
		var ticket = createTicket(alpha, customer);

		var candidates = new UUID[] { customer.membershipId(), otherCustomer.membershipId(),
				disabledAgent.membershipId(), betaAgent.membershipId(), UUID.randomUUID() };
		for (var candidate : candidates) {
			perform(put(ASSIGNEE, alpha, ticket), agent, membershipJson(candidate))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value(INVALID_ASSIGNEE));
		}
		assertNull(stored(alpha, ticket).getAssigneeMembershipId());
	}

	@Test
	void assignmentRequiresAMembershipId() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));

		for (var body : new String[] { "{}", "{\"membershipId\": null}", "{\"membershipId\": \"not-a-uuid\"}" }) {
			perform(put(ASSIGNEE, alpha, ticket), agent, body).andExpect(status().isBadRequest());
		}
	}

	// --- Status --------------------------------------------------------------------------------

	@Test
	void staffTakeATicketFromNewToClosedAndCanReopenItWhileResolved() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, customer);
		var createdAt = stored(alpha, ticket).getUpdatedAt();

		for (var next : new String[] { "IN_PROGRESS", "RESOLVED", "IN_PROGRESS", "RESOLVED", "CLOSED" }) {
			perform(put(STATUS, alpha, ticket), agent, statusJson(next))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(next));
		}

		var closed = stored(alpha, ticket);
		assertEquals(TicketStatus.CLOSED, closed.getStatus());
		assertNotEquals(createdAt, closed.getUpdatedAt());
	}

	@Test
	void disallowedTransitionsAreRejectedAndChangeNothing() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));

		expectConflict(perform(put(STATUS, alpha, ticket), admin, statusJson("CLOSED")),
				"The ticket cannot move from NEW to CLOSED.");
		perform(put(STATUS, alpha, ticket), admin, statusJson("IN_PROGRESS")).andExpect(status().isOk());
		expectConflict(perform(put(STATUS, alpha, ticket), admin, statusJson("NEW")),
				"The ticket cannot move from IN_PROGRESS to NEW.");
		expectConflict(perform(put(STATUS, alpha, ticket), admin, statusJson("CLOSED")),
				"The ticket cannot move from IN_PROGRESS to CLOSED.");

		assertEquals(TicketStatus.IN_PROGRESS, stored(alpha, ticket).getStatus());
	}

	@Test
	void askingForTheCurrentStatusChangesNothing() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));

		perform(put(STATUS, alpha, ticket), agent, statusJson("NEW"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("NEW"));
	}

	@Test
	void aClosedTicketCannotBeChangedAnyMore() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var admin = createMember(alpha, "ADMIN");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));
		perform(put(ASSIGNEE, alpha, ticket), agent, membershipJson(agent.membershipId())).andExpect(status().isOk());
		perform(put(STATUS, alpha, ticket), agent, statusJson("RESOLVED")).andExpect(status().isOk());
		perform(put(STATUS, alpha, ticket), agent, statusJson("CLOSED")).andExpect(status().isOk());

		var closedProblem = "A closed ticket cannot be changed.";
		expectConflict(perform(put(STATUS, alpha, ticket), agent, statusJson("IN_PROGRESS")), closedProblem);
		expectConflict(perform(put(ASSIGNEE, alpha, ticket), agent, membershipJson(admin.membershipId())),
				closedProblem);
		expectConflict(perform(delete(ASSIGNEE, alpha, ticket), agent, null), closedProblem);
		expectConflict(perform(put(PRIORITY, alpha, ticket), agent, priorityJson("HIGH")), closedProblem);

		var closed = stored(alpha, ticket);
		assertEquals(TicketStatus.CLOSED, closed.getStatus());
		assertEquals(agent.membershipId(), closed.getAssigneeMembershipId());
		assertEquals(TicketPriority.MEDIUM, closed.getPriority());
	}

	@Test
	void unknownStatusesAreRejected() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));

		for (var body : new String[] { "{}", statusJson("REOPENED"), statusJson("new") }) {
			perform(put(STATUS, alpha, ticket), agent, body).andExpect(status().isBadRequest());
		}
		assertEquals(TicketStatus.NEW, stored(alpha, ticket).getStatus());
	}

	// --- Priority ------------------------------------------------------------------------------

	@Test
	void staffChangeThePriorityOfAnOpenTicket() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));

		perform(put(PRIORITY, alpha, ticket), agent, priorityJson("HIGH"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.priority").value("HIGH"));
		perform(put(PRIORITY, alpha, ticket), agent, priorityJson("URGENT")).andExpect(status().isBadRequest());
		perform(put(PRIORITY, alpha, ticket), agent, "{}").andExpect(status().isBadRequest());

		assertEquals(TicketPriority.HIGH, stored(alpha, ticket).getPriority());
	}

	// --- Authorization -------------------------------------------------------------------------

	@Test
	void customersCannotAssignOrChangeTheirOwnTickets() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, customer);

		expectForbidden(perform(put(ASSIGNEE, alpha, ticket), customer, membershipJson(agent.membershipId())));
		expectForbidden(perform(delete(ASSIGNEE, alpha, ticket), customer, null));
		expectForbidden(perform(put(STATUS, alpha, ticket), customer, statusJson("RESOLVED")));
		expectForbidden(perform(put(PRIORITY, alpha, ticket), customer, priorityJson("HIGH")));

		var unchanged = stored(alpha, ticket);
		assertNull(unchanged.getAssigneeMembershipId());
		assertEquals(TicketStatus.NEW, unchanged.getStatus());
		assertEquals(TicketPriority.MEDIUM, unchanged.getPriority());
	}

	@Test
	void staffCannotActOnAnotherOrganizationsTickets() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));
		var alphaAgent = createMember(alpha, "AGENT");
		var betaOwner = createMember(beta, "OWNER");

		// Through Alpha's path: not a member there.
		expectNotFound(perform(put(ASSIGNEE, alpha, ticket), betaOwner, membershipJson(alphaAgent.membershipId())),
				"The organization was not found.");
		expectNotFound(perform(put(STATUS, alpha, ticket), betaOwner, statusJson("IN_PROGRESS")),
				"The organization was not found.");
		// Through Beta's own path: the ticket is not there.
		expectNotFound(perform(put(ASSIGNEE, beta, ticket), betaOwner, membershipJson(betaOwner.membershipId())),
				"The ticket was not found.");
		expectNotFound(perform(delete(ASSIGNEE, beta, ticket), betaOwner, null), "The ticket was not found.");
		expectNotFound(perform(put(STATUS, beta, ticket), betaOwner, statusJson("IN_PROGRESS")),
				"The ticket was not found.");
		expectNotFound(perform(put(PRIORITY, beta, ticket), betaOwner, priorityJson("HIGH")),
				"The ticket was not found.");

		var unchanged = stored(alpha, ticket);
		assertNull(unchanged.getAssigneeMembershipId());
		assertEquals(TicketStatus.NEW, unchanged.getStatus());
		assertEquals(TicketPriority.MEDIUM, unchanged.getPriority());
	}

	@Test
	void requiresAnAuthenticatedSessionAndACsrfToken() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var ticket = createTicket(alpha, createMember(alpha, "CUSTOMER"));

		mockMvc.perform(put(STATUS, alpha, ticket).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(statusJson("IN_PROGRESS"))).andExpect(status().isUnauthorized());
		mockMvc.perform(put(STATUS, alpha, ticket).session(agent.session())
			.contentType(MediaType.APPLICATION_JSON)
			.content(statusJson("IN_PROGRESS"))).andExpect(status().isForbidden());
		mockMvc.perform(delete(ASSIGNEE, alpha, ticket).session(agent.session())).andExpect(status().isForbidden());

		assertEquals(TicketStatus.NEW, stored(alpha, ticket).getStatus());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID membershipId, MockHttpSession session) {
	}

	private static String membershipJson(UUID membershipId) {
		return "{\"membershipId\": \"%s\"}".formatted(membershipId);
	}

	private static String statusJson(String status) {
		return "{\"status\": \"%s\"}".formatted(status);
	}

	private static String priorityJson(String priority) {
		return "{\"priority\": \"%s\"}".formatted(priority);
	}

	private ResultActions perform(MockHttpServletRequestBuilder request, Member member, String body) throws Exception {
		request.session(member.session()).with(csrf());
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return mockMvc.perform(request);
	}

	private void expectConflict(ResultActions result, String detail) throws Exception {
		result.andExpect(status().isConflict())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value(detail));
	}

	private void expectNotFound(ResultActions result, String detail) throws Exception {
		result.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value(detail));
	}

	private void expectForbidden(ResultActions result) throws Exception {
		result.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private UUID createTicket(UUID organizationId, Member requester) throws Exception {
		var result = perform(post(TICKETS, organizationId), requester,
				"{\"subject\": \"Help\", \"description\": \"Something is broken.\"}")
			.andExpect(status().isCreated())
			.andReturn();
		return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
	}

	private Ticket stored(UUID organizationId, UUID ticketId) {
		return inOrganization(organizationId, () -> tickets.findById(ticketId).orElseThrow());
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

	private void disable(UUID organizationId, UUID membershipId) {
		inOrganization(organizationId, () -> jdbcTemplate.update(
				"UPDATE organizations.organization_memberships SET status = 'DISABLED' WHERE id = ?", membershipId));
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
