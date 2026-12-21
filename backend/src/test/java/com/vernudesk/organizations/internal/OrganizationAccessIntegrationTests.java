package com.vernudesk.organizations.internal;

import java.sql.SQLException;
import java.util.UUID;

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

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Active membership and permission on every organization request (VD-S1-07, ADR-0006 section 5),
 * exercised through {@code GET /api/organizations/{organizationId}} ({@code organization:read}) and
 * {@code GET /api/organizations/{organizationId}/members} ({@code members:read}).
 *
 * <p>Expected answers: {@code 404} when the account is not an active member of an active
 * organization (without revealing whether it exists) and {@code 403} when it is a member without
 * the permission. Written before the implementation (test first).
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrganizationAccessIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";

	private static final OrganizationStatus[] INACTIVE_STATUSES = { OrganizationStatus.PENDING,
			OrganizationStatus.SUSPENDED, OrganizationStatus.ARCHIVED, OrganizationStatus.PENDING_DELETION };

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
	private OrganizationDatabaseContext organizationContext;

	@Autowired
	private OrganizationRepository organizations;

	@Autowired
	private OrganizationMembershipRepository memberships;

	// --- Positive cases ------------------------------------------------------------------------

	@Test
	void memberReadsItsOrganizationWithItsOwnRoleThere() throws Exception {
		var account = createAccount("Account");
		var organizationA = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var organizationB = createOrganization("Bravo", OrganizationStatus.ACTIVE);
		addMembership(organizationA, account.id(), MembershipRole.AGENT);
		addMembership(organizationB, account.id(), MembershipRole.CUSTOMER);
		var session = signIn(account);

		mockMvc.perform(get("/api/organizations/{id}", organizationA.id()).session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(organizationA.id().toString()))
			.andExpect(jsonPath("$.slug").value(organizationA.slug()))
			.andExpect(jsonPath("$.name").value("Alpha"))
			.andExpect(jsonPath("$.role").value("AGENT"));
		mockMvc.perform(get("/api/organizations/{id}", organizationB.id()).session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("CUSTOMER"));
	}

	@Test
	void membersListContainsOnlyTheRequestedOrganization() throws Exception {
		var agent = createAccount("Agent");
		var owner = createAccount("Owner");
		var customer = createAccount("Customer");
		var outsider = createAccount("Outsider");
		var organizationA = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var organizationB = createOrganization("Bravo", OrganizationStatus.ACTIVE);
		var agentMembership = addMembership(organizationA, agent.id(), MembershipRole.AGENT);
		addMembership(organizationA, owner.id(), MembershipRole.OWNER);
		addMembership(organizationA, customer.id(), MembershipRole.CUSTOMER);
		addMembership(organizationB, outsider.id(), MembershipRole.OWNER);

		mockMvc.perform(get("/api/organizations/{id}/members", organizationA.id()).session(signIn(agent)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(3)))
			.andExpect(jsonPath("$[?(@.userId == '%s')].membershipId".formatted(agent.id()))
				.value(containsInAnyOrder(agentMembership.toString())))
			.andExpect(jsonPath("$[*].userId").value(containsInAnyOrder(agent.id().toString(),
					owner.id().toString(), customer.id().toString())))
			.andExpect(jsonPath("$[?(@.displayName == 'Owner')].role").value(containsInAnyOrder("OWNER")))
			.andExpect(jsonPath("$[?(@.displayName == 'Customer')].role").value(containsInAnyOrder("CUSTOMER")));
	}

	// --- Not an active member: 404 -------------------------------------------------------------

	@Test
	void accountCannotReachAnOrganizationItDoesNotBelongTo() throws Exception {
		var account = createAccount("Account");
		var other = createAccount("Other");
		var own = createOrganization("Own", OrganizationStatus.ACTIVE);
		var foreign = createOrganization("Foreign", OrganizationStatus.ACTIVE);
		addMembership(own, account.id(), MembershipRole.OWNER);
		addMembership(foreign, other.id(), MembershipRole.OWNER);
		var session = signIn(account);

		expectNotFound(mockMvc.perform(get("/api/organizations/{id}", foreign.id()).session(session)));
		expectNotFound(mockMvc.perform(get("/api/organizations/{id}/members", foreign.id()).session(session)));
	}

	@Test
	void foreignAndNonexistentOrganizationsLookTheSame() throws Exception {
		var account = createAccount("Account");
		var other = createAccount("Other");
		var foreign = createOrganization("Foreign", OrganizationStatus.ACTIVE);
		addMembership(foreign, other.id(), MembershipRole.OWNER);
		var session = signIn(account);

		var foreignDetail = detailOf(expectNotFound(
				mockMvc.perform(get("/api/organizations/{id}", foreign.id()).session(session))));
		var missingDetail = detailOf(expectNotFound(
				mockMvc.perform(get("/api/organizations/{id}", UUID.randomUUID()).session(session))));

		assertEquals(missingDetail, foreignDetail);
	}

	@Test
	void disablingTheMembershipRemovesAccessButKeepsTheAccount() throws Exception {
		var account = createAccount("Account");
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var membershipId = addMembership(organization, account.id(), MembershipRole.ADMIN);
		disableMembership(organization, membershipId);
		var session = signIn(account);

		expectNotFound(mockMvc.perform(get("/api/organizations/{id}", organization.id()).session(session)));
		expectNotFound(mockMvc.perform(get("/api/organizations/{id}/members", organization.id()).session(session)));
		mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
	}

	@Test
	void inactiveOrganizationsAreNotReachable() throws Exception {
		var account = createAccount("Account");
		var session = signIn(account);
		for (var organizationStatus : INACTIVE_STATUSES) {
			var organization = createOrganization(organizationStatus.name(), organizationStatus);
			addMembership(organization, account.id(), MembershipRole.OWNER);

			expectNotFound(mockMvc.perform(get("/api/organizations/{id}", organization.id()).session(session)));
			expectNotFound(
					mockMvc.perform(get("/api/organizations/{id}/members", organization.id()).session(session)));
		}
	}

	@Test
	void platformOperatorHasNoAccessToOrganizationData() throws Exception {
		var operator = createAccount("Operator");
		assignPlatformOperator(operator.id());
		var other = createAccount("Other");
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		addMembership(organization, other.id(), MembershipRole.OWNER);
		var session = signIn(operator);

		expectNotFound(mockMvc.perform(get("/api/organizations/{id}", organization.id()).session(session)));
		expectNotFound(mockMvc.perform(get("/api/organizations/{id}/members", organization.id()).session(session)));
	}

	@Test
	void identifiersSentByTheClientAreIgnored() throws Exception {
		var account = createAccount("Account");
		var owner = createAccount("Owner");
		var foreign = createOrganization("Foreign", OrganizationStatus.ACTIVE);
		addMembership(foreign, owner.id(), MembershipRole.OWNER);

		expectNotFound(mockMvc.perform(get("/api/organizations/{id}/members", foreign.id())
			.session(signIn(account))
			.param("userId", owner.id().toString())
			.header("X-User-Id", owner.id().toString())
			.header("X-Organization-Id", foreign.id().toString())));
	}

	// --- Member without the permission: 403 ----------------------------------------------------

	@Test
	void customerCanReadTheOrganizationButNotItsMembers() throws Exception {
		var customer = createAccount("Customer");
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		addMembership(organization, customer.id(), MembershipRole.CUSTOMER);
		var session = signIn(customer);

		mockMvc.perform(get("/api/organizations/{id}", organization.id()).session(session))
			.andExpect(status().isOk());
		expectForbidden(mockMvc.perform(get("/api/organizations/{id}/members", organization.id()).session(session)));
	}

	@Test
	void permissionsAreNotCarriedAcrossOrganizations() throws Exception {
		var account = createAccount("Account");
		var organizationA = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var organizationB = createOrganization("Bravo", OrganizationStatus.ACTIVE);
		addMembership(organizationA, account.id(), MembershipRole.OWNER);
		addMembership(organizationB, account.id(), MembershipRole.CUSTOMER);
		var session = signIn(account);

		mockMvc.perform(get("/api/organizations/{id}/members", organizationA.id()).session(session))
			.andExpect(status().isOk());
		expectForbidden(mockMvc.perform(get("/api/organizations/{id}/members", organizationB.id()).session(session)));
	}

	@Test
	void platformRoleAddsNothingToACustomerMembership() throws Exception {
		var operator = createAccount("Operator");
		assignPlatformOperator(operator.id());
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		addMembership(organization, operator.id(), MembershipRole.CUSTOMER);

		expectForbidden(mockMvc.perform(
				get("/api/organizations/{id}/members", organization.id()).session(signIn(operator))));
	}

	// --- No session: 401 -----------------------------------------------------------------------

	@Test
	void requiresAnAuthenticatedSession() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);

		for (var path : new String[] { "/api/organizations/{id}", "/api/organizations/{id}/members" }) {
			mockMvc.perform(get(path, organization.id()))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		}
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Account(UUID id, String email) {
	}

	private record OrganizationRef(UUID id, String slug) {
	}

	private ResultActions expectNotFound(ResultActions result) throws Exception {
		return result.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private ResultActions expectForbidden(ResultActions result) throws Exception {
		return result.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private static String detailOf(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.detail");
	}

	private Account createAccount(String displayName) {
		var email = "account-" + UUID.randomUUID() + "@example.com";
		var id = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				email, displayName);
		jdbcTemplate.update("INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, ?)", id,
				passwordEncoder.encode(PASSWORD));
		return new Account(id, email);
	}

	/** Platform roles can only be granted by the owner role until P-5 is resolved (ADR-0006). */
	private static void assignPlatformOperator(UUID userId) throws SQLException {
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.executeUpdate("""
					INSERT INTO organizations.platform_user_roles (user_id, role_id)
					SELECT '%s', id FROM organizations.roles WHERE scope = 'PLATFORM' AND code = 'PLATFORM_OPERATOR'"""
				.formatted(userId));
		}
	}

	private OrganizationRef createOrganization(String name, OrganizationStatus status) {
		var slug = "org-" + UUID.randomUUID();
		var id = transactionTemplate.execute(transaction -> {
			var organization = organizations.save(new Organization(slug, name, status));
			organizationContext.bind(organization.getId());
			return organization.getId();
		});
		return new OrganizationRef(id, slug);
	}

	private UUID addMembership(OrganizationRef organization, UUID userId, MembershipRole role) {
		return transactionTemplate.execute(transaction -> {
			organizationContext.bind(organization.id());
			return memberships.save(new OrganizationMembership(organization.id(), userId, role)).getId();
		});
	}

	private void disableMembership(OrganizationRef organization, UUID membershipId) {
		transactionTemplate.executeWithoutResult(transaction -> {
			organizationContext.bind(organization.id());
			memberships.findById(membershipId).orElseThrow().disable();
		});
	}

	private MockHttpSession signIn(Account account) throws Exception {
		var result = mockMvc.perform(post("/api/auth/login").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(account.email(), PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}
}
