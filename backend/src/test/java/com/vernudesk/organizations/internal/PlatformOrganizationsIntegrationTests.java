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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Onboarding of organizations by the platform operator (VD-S1-04, VD-038, ADR-0008): create an
 * organization and invite its first owner or administrator, without ever reaching its data.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PlatformOrganizationsIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String NEW_PASSWORD = "a brand new passphrase";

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

	// --- Create --------------------------------------------------------------------------------

	@Test
	void theOperatorCreatesAnActiveOrganizationWithoutBecomingAMember() throws Exception {
		var operator = createOperator();
		var session = signIn(operator);
		var slug = newSlug();

		var id = idOf(create(session, slug, "  Acme Support  ")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.slug").value(slug))
			.andExpect(jsonPath("$.name").value("Acme Support"))
			.andExpect(jsonPath("$.status").value("ACTIVE")));

		assertEquals("ACTIVE", inOrganization(id, () -> jdbcTemplate.queryForObject(
				"SELECT status FROM organizations.organizations WHERE id = ?", String.class, id)));
		assertEquals(0, membershipCount(id), "the operator gets no membership");
		expectProblem(mockMvc.perform(get("/api/organizations/{id}", id).session(session)), 404);
		expectProblem(mockMvc.perform(get("/api/organizations/{id}/members", id).session(session)), 404);
	}

	@Test
	void onlyAccountsWithTheCreatePermissionCanCreate() throws Exception {
		var owner = createAccount("Owner of another organization");
		var organization = createOrganization(OrganizationStatus.ACTIVE);
		addMembership(organization, owner.id(), MembershipRole.OWNER);

		expectProblem(create(signIn(owner), newSlug(), "Nope"), 403);
		mockMvc.perform(post("/api/platform/organizations").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(organizationBody(newSlug(), "Anonymous")))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/platform/organizations").session(signIn(createOperator()))
			.contentType(MediaType.APPLICATION_JSON)
			.content(organizationBody(newSlug(), "Without CSRF")))
			.andExpect(status().isForbidden());
	}

	@Test
	void invalidOrDuplicateSlugsAreRejected() throws Exception {
		var session = signIn(createOperator());
		var slug = newSlug();
		create(session, slug, "First").andExpect(status().isCreated());

		expectProblem(create(session, slug, "Second"), 409);
		expectProblem(create(session, "Has Spaces", "Bad slug"), 400);
		expectProblem(create(session, "-leading-hyphen", "Bad slug"), 400);
		expectProblem(create(session, newSlug(), "   "), 400);
	}

	// --- First owner or administrator ---------------------------------------------------------

	@Test
	void theFirstOwnerAcceptsAndThenTheOperatorCannotInviteAgain() throws Exception {
		var session = signIn(createOperator());
		var organization = idOf(create(session, newSlug(), "Acme"));
		var email = newEmail();

		var response = inviteFirstAdmin(session, organization, email, "OWNER")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.invitation.email").value(email))
			.andExpect(jsonPath("$.invitation.role").value("OWNER"))
			.andExpect(jsonPath("$.acceptUrl").exists())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String token = JsonPath.read(response, "$.token");

		accept(organization, token, "First Owner").andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("OWNER"));
		assertEquals(1, membershipCount(organization));
		assertEquals("OWNER", inOrganization(organization, () -> jdbcTemplate.queryForObject(
				"SELECT role FROM organizations.organization_memberships WHERE organization_id = ?", String.class,
				organization)));

		expectProblem(inviteFirstAdmin(session, organization, newEmail(), "ADMIN"), 409);
	}

	@Test
	void theFirstInvitationCanGrantAdminButNoOtherRole() throws Exception {
		var session = signIn(createOperator());
		var organization = idOf(create(session, newSlug(), "Acme"));

		expectProblem(inviteFirstAdmin(session, organization, newEmail(), "AGENT"), 400);
		expectProblem(inviteFirstAdmin(session, organization, newEmail(), "CUSTOMER"), 400);
		inviteFirstAdmin(session, organization, newEmail(), "ADMIN").andExpect(status().isCreated())
			.andExpect(jsonPath("$.invitation.role").value("ADMIN"));
	}

	@Test
	void aNewFirstInvitationRevokesThePreviousOne() throws Exception {
		var session = signIn(createOperator());
		var organization = idOf(create(session, newSlug(), "Acme"));

		var mistyped = tokenOf(inviteFirstAdmin(session, organization, newEmail(), "OWNER"));
		var corrected = tokenOf(inviteFirstAdmin(session, organization, newEmail(), "OWNER"));

		expectProblem(preview(organization, mistyped), 404);
		preview(organization, corrected).andExpect(status().isOk());
		expectProblem(accept(organization, mistyped, "Too Late"), 404);
		accept(organization, corrected, "Right Person").andExpect(status().isOk());
	}

	@Test
	void theOperatorOnlyInvitesIntoActiveOrganizationsThatExist() throws Exception {
		var session = signIn(createOperator());
		var suspended = createOrganization(OrganizationStatus.SUSPENDED);

		expectProblem(inviteFirstAdmin(session, suspended, newEmail(), "OWNER"), 404);
		expectProblem(inviteFirstAdmin(session, UUID.randomUUID(), newEmail(), "OWNER"), 404);
	}

	@Test
	void anOrganizationWithAnActiveAdministratorIsManagedByItsMembers() throws Exception {
		var session = signIn(createOperator());
		var organization = createOrganization(OrganizationStatus.ACTIVE);
		addMembership(organization, createAccount("Admin").id(), MembershipRole.ADMIN);

		expectProblem(inviteFirstAdmin(session, organization, newEmail(), "OWNER"), 409);
	}

	@Test
	void membersCannotUseTheOperatorsInvitation() throws Exception {
		var organization = createOrganization(OrganizationStatus.ACTIVE);
		var owner = createAccount("Owner");
		addMembership(organization, owner.id(), MembershipRole.OWNER);
		var other = createOrganization(OrganizationStatus.ACTIVE);

		expectProblem(inviteFirstAdmin(signIn(owner), organization, newEmail(), "ADMIN"), 403);
		expectProblem(inviteFirstAdmin(signIn(owner), other, newEmail(), "OWNER"), 403);
		assertEquals(1, membershipCount(organization));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Account(UUID id, String email) {
	}

	private ResultActions create(MockHttpSession session, String slug, String name) throws Exception {
		return mockMvc.perform(post("/api/platform/organizations").session(session).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(organizationBody(slug, name)));
	}

	private ResultActions inviteFirstAdmin(MockHttpSession session, UUID organizationId, String email, String role)
			throws Exception {
		return mockMvc.perform(post("/api/platform/organizations/{id}/first-admin-invitation", organizationId)
			.session(session)
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"role\":\"%s\"}".formatted(email, role)));
	}

	private ResultActions preview(UUID organizationId, String token) throws Exception {
		return mockMvc.perform(post("/api/invitations/preview").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"organizationId\":\"%s\",\"token\":\"%s\"}".formatted(organizationId, token)));
	}

	private ResultActions accept(UUID organizationId, String token, String displayName) throws Exception {
		return mockMvc.perform(post("/api/invitations/accept").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"organizationId\":\"%s\",\"token\":\"%s\",\"displayName\":\"%s\",\"password\":\"%s\"}"
				.formatted(organizationId, token, displayName, NEW_PASSWORD)));
	}

	private static String organizationBody(String slug, String name) {
		return "{\"slug\":\"%s\",\"name\":\"%s\"}".formatted(slug, name);
	}

	private static UUID idOf(ResultActions result) throws Exception {
		String id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
		return UUID.fromString(id);
	}

	private static String tokenOf(ResultActions result) throws Exception {
		return JsonPath.read(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
				"$.token");
	}

	private static ResultActions expectProblem(ResultActions result, int status) throws Exception {
		return result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private static String newSlug() {
		return "acme-" + UUID.randomUUID();
	}

	private static String newEmail() {
		return "first-admin-" + UUID.randomUUID() + "@example.com";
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

	/** Platform roles are granted only by the owner role (ADR-0006, VD-038). */
	private Account createOperator() throws SQLException {
		var account = createAccount("Operator");
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.executeUpdate("""
					INSERT INTO organizations.platform_user_roles (user_id, role_id)
					SELECT '%s', id FROM organizations.roles WHERE scope = 'PLATFORM' AND code = 'PLATFORM_OPERATOR'"""
				.formatted(account.id()));
		}
		return account;
	}

	private UUID createOrganization(OrganizationStatus status) {
		return transactionTemplate.execute(transaction -> {
			var organization = organizations.save(new Organization(newSlug(), "Existing", status));
			organizationContext.bind(organization.getId());
			return organization.getId();
		});
	}

	private void addMembership(UUID organizationId, UUID userId, MembershipRole role) {
		transactionTemplate.executeWithoutResult(transaction -> {
			organizationContext.bind(organizationId);
			memberships.save(new OrganizationMembership(organizationId, userId, role));
		});
	}

	private int membershipCount(UUID organizationId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM organizations.organization_memberships WHERE organization_id = ?", Integer.class,
				organizationId));
	}

	private <T> T inOrganization(UUID organizationId, java.util.function.Supplier<T> work) {
		return transactionTemplate.execute(transaction -> {
			organizationContext.bind(organizationId);
			return work.get();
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
