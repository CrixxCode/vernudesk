package com.vernudesk.organizations.internal;

import java.security.MessageDigest;
import java.util.Base64;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Invitations (VD-S1-08, VD-037, ADR-0007): issue, list and revoke by members; preview and
 * single-use acceptance by the invited person, with a new or an existing account.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InvitationIntegrationTests {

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

	// --- Issue, list and revoke ----------------------------------------------------------------

	@Test
	void adminInvitesACustomerAndSeesTheTokenOnlyOnce() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var admin = createMember(organization, "Admin", MembershipRole.ADMIN);
		var session = signIn(admin);
		var email = newEmail();

		var response = issue(session, organization, email.toUpperCase(), "CUSTOMER")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.invitation.email").value(email))
			.andExpect(jsonPath("$.invitation.role").value("CUSTOMER"))
			.andExpect(jsonPath("$.invitation.status").value("PENDING"))
			.andExpect(jsonPath("$.acceptUrl").value(containsString("#organization=" + organization.id())))
			.andReturn()
			.getResponse()
			.getContentAsString();
		String token = JsonPath.read(response, "$.token");
		String invitationId = JsonPath.read(response, "$.invitation.id");

		assertEquals(43, token.length());
		assertThat(JsonPath.read(response, "$.acceptUrl"), endsWith("&token=" + token));
		assertArrayEquals(sha256(Base64.getUrlDecoder().decode(token)), storedTokenHash(organization, invitationId),
				"only the SHA-256 hash of the token is stored");
		mockMvc.perform(get("/api/organizations/{id}/invitations", organization.id()).session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(invitationId))
			.andExpect(jsonPath("$[0].token").doesNotExist())
			.andExpect(content().string(not(containsString(token))));
	}

	@Test
	void onlyMembersWithInvitationsManageCanInvite() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var agent = createMember(organization, "Agent", MembershipRole.AGENT);
		var customer = createMember(organization, "Customer", MembershipRole.CUSTOMER);
		var outsider = createAccount("Outsider");

		expectProblem(issue(signIn(agent), organization, newEmail(), "CUSTOMER"), 403);
		expectProblem(issue(signIn(customer), organization, newEmail(), "CUSTOMER"), 403);
		expectProblem(issue(signIn(outsider), organization, newEmail(), "CUSTOMER"), 404);
		expectProblem(mockMvc.perform(get("/api/organizations/{id}/invitations", organization.id())
			.session(signIn(agent))), 403);
	}

	@Test
	void onlyTheOwnerInvitesAdministratorsAndNobodyInvitesOwners() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var owner = createMember(organization, "Owner", MembershipRole.OWNER);
		var admin = createMember(organization, "Admin", MembershipRole.ADMIN);

		expectProblem(issue(signIn(admin), organization, newEmail(), "ADMIN"), 403);
		issue(signIn(owner), organization, newEmail(), "ADMIN").andExpect(status().isCreated());
		expectProblem(issue(signIn(owner), organization, newEmail(), "OWNER"), 400);
	}

	@Test
	void invalidRequestsAreRejected() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));

		expectProblem(issue(session, organization, "not-an-email", "CUSTOMER"), 400);
		expectProblem(issue(session, organization, newEmail(), "SUPERUSER"), 400);
		expectProblem(issue(session, organization, newEmail(), "PLATFORM_OPERATOR"), 400);
	}

	@Test
	void aSecondPendingInvitationIsRejectedButAnExpiredOneIsReplaced() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var email = newEmail();
		var first = idOf(issue(session, organization, email, "CUSTOMER").andExpect(status().isCreated()));

		expectProblem(issue(session, organization, email, "AGENT"), 409);

		expire(organization, first);
		issue(session, organization, email, "AGENT").andExpect(status().isCreated());
		assertEquals("EXPIRED", invitationStatus(organization, first));
	}

	@Test
	void activeMembersCannotBeInvitedAgain() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var agent = createMember(organization, "Agent", MembershipRole.AGENT);

		expectProblem(issue(session, organization, agent.email(), "CUSTOMER"), 409);
	}

	@Test
	void revokedInvitationsCannotBeAccepted() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var issued = issued(issue(session, organization, newEmail(), "CUSTOMER"));

		mockMvc.perform(delete("/api/organizations/{org}/invitations/{id}", organization.id(), issued.id())
			.session(session)
			.with(csrf())).andExpect(status().isNoContent());

		expectProblem(accept(null, organization.id(), issued.token(), "New Person", NEW_PASSWORD), 404);
		expectProblem(mockMvc.perform(delete("/api/organizations/{org}/invitations/{id}", organization.id(),
				issued.id()).session(session).with(csrf())), 409);
		assertEquals("REVOKED", invitationStatus(organization, issued.id()));
	}

	@Test
	void anAdministratorCannotRevokeAnAdminInvitation() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var owner = createMember(organization, "Owner", MembershipRole.OWNER);
		var admin = createMember(organization, "Admin", MembershipRole.ADMIN);
		var issued = issued(issue(signIn(owner), organization, newEmail(), "ADMIN"));

		expectProblem(mockMvc.perform(delete("/api/organizations/{org}/invitations/{id}", organization.id(),
				issued.id()).session(signIn(admin)).with(csrf())), 403);
		assertEquals("PENDING", invitationStatus(organization, issued.id()));
	}

	@Test
	void invitationsOfAnotherOrganizationCannotBeRevoked() throws Exception {
		var organizationA = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var organizationB = createOrganization("Bravo", OrganizationStatus.ACTIVE);
		var adminA = signIn(createMember(organizationA, "Admin A", MembershipRole.ADMIN));
		var adminB = signIn(createMember(organizationB, "Admin B", MembershipRole.ADMIN));
		var issuedInB = issued(issue(adminB, organizationB, newEmail(), "CUSTOMER"));

		expectProblem(mockMvc.perform(delete("/api/organizations/{org}/invitations/{id}", organizationA.id(),
				issuedInB.id()).session(adminA).with(csrf())), 404);
		expectProblem(mockMvc.perform(delete("/api/organizations/{org}/invitations/{id}", organizationB.id(),
				issuedInB.id()).session(adminA).with(csrf())), 404);
		assertEquals("PENDING", invitationStatus(organizationB, issuedInB.id()));
	}

	// --- Preview and acceptance ----------------------------------------------------------------

	@Test
	void aNewPersonAcceptsWithANewAccountAndCanSignIn() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var email = newEmail();
		var issued = issued(issue(session, organization, email, "CUSTOMER"));

		mockMvc.perform(post("/api/invitations/preview").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(tokenBody(organization.id(), issued.token())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.organizationName").value("Alpha"))
			.andExpect(jsonPath("$.email").value(email))
			.andExpect(jsonPath("$.role").value("CUSTOMER"))
			.andExpect(jsonPath("$.accountExists").value(false));

		accept(null, organization.id(), issued.token(), "  New Person ", NEW_PASSWORD)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.organizationId").value(organization.id().toString()))
			.andExpect(jsonPath("$.role").value("CUSTOMER"));

		var newSession = signIn(new Account(null, email), NEW_PASSWORD);
		mockMvc.perform(get("/api/auth/me").session(newSession))
			.andExpect(jsonPath("$.displayName").value("New Person"));
		mockMvc.perform(get("/api/organizations").session(newSession))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(organization.id().toString()))
			.andExpect(jsonPath("$[0].role").value("CUSTOMER"));
		assertEquals("ACCEPTED", invitationStatus(organization, issued.id()));
	}

	@Test
	void anInvitationCanBeUsedOnlyOnce() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var issued = issued(issue(session, organization, newEmail(), "CUSTOMER"));

		accept(null, organization.id(), issued.token(), "New Person", NEW_PASSWORD).andExpect(status().isOk());

		expectProblem(accept(null, organization.id(), issued.token(), "Someone Else", NEW_PASSWORD), 404);
		expectProblem(mockMvc.perform(post("/api/invitations/preview").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(tokenBody(organization.id(), issued.token()))), 404);
	}

	@Test
	void expiredInvitationsAreRejected() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var email = newEmail();
		var issued = issued(issue(session, organization, email, "CUSTOMER"));
		expire(organization, issued.id());

		expectProblem(accept(null, organization.id(), issued.token(), "New Person", NEW_PASSWORD), 404);
		assertFalse(accountExists(email), "a rejected acceptance creates no account");
		mockMvc.perform(get("/api/organizations/{id}/invitations", organization.id()).session(session))
			.andExpect(jsonPath("$[0].status").value("EXPIRED"));
	}

	@Test
	void wrongTokensAndWrongOrganizationsLookTheSame() throws Exception {
		var organizationA = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var organizationB = createOrganization("Bravo", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organizationA, "Admin", MembershipRole.ADMIN));
		createMember(organizationB, "Admin B", MembershipRole.ADMIN);
		var issued = issued(issue(session, organizationA, newEmail(), "CUSTOMER"));
		var otherToken = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);

		var details = new String[] {
				detailOf(expectProblem(accept(null, organizationB.id(), issued.token(), "Name", NEW_PASSWORD), 404)),
				detailOf(expectProblem(accept(null, UUID.randomUUID(), issued.token(), "Name", NEW_PASSWORD), 404)),
				detailOf(expectProblem(accept(null, organizationA.id(), otherToken, "Name", NEW_PASSWORD), 404)),
				detailOf(expectProblem(accept(null, organizationA.id(), "not-a-token", "Name", NEW_PASSWORD), 404)) };

		for (var detail : details) {
			assertEquals(details[0], detail);
		}
		assertEquals("PENDING", invitationStatus(organizationA, issued.id()));
	}

	@Test
	void invitationsOfAnInactiveOrganizationCannotBeAccepted() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var issued = issued(issue(session, organization, newEmail(), "CUSTOMER"));
		setOrganizationStatus(organization, OrganizationStatus.SUSPENDED);

		expectProblem(accept(null, organization.id(), issued.token(), "New Person", NEW_PASSWORD), 404);
	}

	@Test
	void anExistingAccountMustSignInWithTheInvitedAddress() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var adminSession = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var invited = createAccount("Invited");
		var someoneElse = createAccount("Someone else");
		var issued = issued(issue(adminSession, organization, invited.email(), "AGENT"));

		mockMvc.perform(post("/api/invitations/preview").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(tokenBody(organization.id(), issued.token())))
			.andExpect(jsonPath("$.accountExists").value(true));
		expectProblem(accept(null, organization.id(), issued.token(), "Hijacker", NEW_PASSWORD), 401);
		expectProblem(accept(signIn(someoneElse), organization.id(), issued.token(), null, null), 403);
		assertEquals("PENDING", invitationStatus(organization, issued.id()));

		var invitedSession = signIn(invited);
		accept(invitedSession, organization.id(), issued.token(), null, null)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.userId").value(invited.id().toString()))
			.andExpect(jsonPath("$.role").value("AGENT"));
		signIn(invited); // the password did not change
	}

	@Test
	void aSignedInAccountCannotAcceptAnInvitationForANewAddress() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var adminSession = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var email = newEmail();
		var issued = issued(issue(adminSession, organization, email, "CUSTOMER"));

		expectProblem(accept(signIn(createAccount("Signed in")), organization.id(), issued.token(), "Name",
				NEW_PASSWORD), 403);
		assertFalse(accountExists(email));
	}

	@Test
	void sameAccountBecomesAgentInOneOrganizationAndCustomerInAnother() throws Exception {
		var organizationA = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var organizationB = createOrganization("Bravo", OrganizationStatus.ACTIVE);
		var adminA = signIn(createMember(organizationA, "Admin A", MembershipRole.ADMIN));
		var adminB = signIn(createMember(organizationB, "Admin B", MembershipRole.ADMIN));
		var email = newEmail();
		var toA = issued(issue(adminA, organizationA, email, "AGENT"));
		var toB = issued(issue(adminB, organizationB, email, "CUSTOMER"));

		accept(null, organizationA.id(), toA.token(), "Person", NEW_PASSWORD).andExpect(status().isOk());
		var session = signIn(new Account(null, email), NEW_PASSWORD);
		accept(session, organizationB.id(), toB.token(), null, null).andExpect(status().isOk());

		mockMvc.perform(get("/api/organizations").session(session))
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].role").value("AGENT"))
			.andExpect(jsonPath("$[1].role").value("CUSTOMER"));
		expectProblem(mockMvc.perform(get("/api/organizations/{id}/members", organizationB.id()).session(session)),
				403);
	}

	@Test
	void aDisabledMembershipIsReactivatedWithTheInvitedRole() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var adminSession = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var former = createAccount("Former agent");
		var membershipId = addMembership(organization, former.id(), MembershipRole.AGENT);
		disableMembership(organization, membershipId);
		var issued = issued(issue(adminSession, organization, former.email(), "CUSTOMER"));

		accept(signIn(former), organization.id(), issued.token(), null, null).andExpect(status().isOk());

		mockMvc.perform(get("/api/organizations/{id}", organization.id()).session(signIn(former)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("CUSTOMER"));
		assertEquals(1, membershipCount(organization, former.id()), "the same membership row is reused");
	}

	@Test
	void aNewAccountNeedsANameAndAValidPassword() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var email = newEmail();
		var issued = issued(issue(session, organization, email, "CUSTOMER"));

		expectProblem(accept(null, organization.id(), issued.token(), null, NEW_PASSWORD), 400);
		expectProblem(accept(null, organization.id(), issued.token(), "   ", NEW_PASSWORD), 400);
		expectProblem(accept(null, organization.id(), issued.token(), "New Person", null), 400);
		expectProblem(accept(null, organization.id(), issued.token(), "New Person", "too short"), 400);
		expectProblem(accept(null, organization.id(), issued.token(), "New Person", "é".repeat(37)), 400);

		assertFalse(accountExists(email));
		assertEquals("PENDING", invitationStatus(organization, issued.id()));
	}

	@Test
	void acceptanceRequiresTheCsrfToken() throws Exception {
		var organization = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var session = signIn(createMember(organization, "Admin", MembershipRole.ADMIN));
		var issued = issued(issue(session, organization, newEmail(), "CUSTOMER"));

		mockMvc.perform(post("/api/invitations/accept")
			.contentType(MediaType.APPLICATION_JSON)
			.content(acceptBody(organization.id(), issued.token(), "New Person", NEW_PASSWORD)))
			.andExpect(status().isForbidden());
		assertEquals("PENDING", invitationStatus(organization, issued.id()));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Account(UUID id, String email) {
	}

	private record OrganizationRef(UUID id) {
	}

	private record Issued(String id, String token) {
	}

	private ResultActions issue(MockHttpSession session, OrganizationRef organization, String email, String role)
			throws Exception {
		return mockMvc.perform(post("/api/organizations/{id}/invitations", organization.id()).session(session)
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"role\":\"%s\"}".formatted(email, role)));
	}

	private ResultActions accept(MockHttpSession session, UUID organizationId, String token, String displayName,
			String password) throws Exception {
		MockHttpServletRequestBuilder request = post("/api/invitations/accept").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(acceptBody(organizationId, token, displayName, password));
		if (session != null) {
			request = request.session(session);
		}
		return mockMvc.perform(request);
	}

	private static String tokenBody(UUID organizationId, String token) {
		return "{\"organizationId\":\"%s\",\"token\":\"%s\"}".formatted(organizationId, token);
	}

	private static String acceptBody(UUID organizationId, String token, String displayName, String password) {
		return "{\"organizationId\":\"%s\",\"token\":\"%s\",\"displayName\":%s,\"password\":%s}".formatted(
				organizationId, token, jsonString(displayName), jsonString(password));
	}

	private static String jsonString(String value) {
		return value == null ? "null" : "\"" + value + "\"";
	}

	private static Issued issued(ResultActions result) throws Exception {
		var body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return new Issued(JsonPath.read(body, "$.invitation.id"), JsonPath.read(body, "$.token"));
	}

	private static String idOf(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.invitation.id");
	}

	private static ResultActions expectProblem(ResultActions result, int status) throws Exception {
		return result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	private static String detailOf(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.detail");
	}

	private static byte[] sha256(byte[] value) throws Exception {
		return MessageDigest.getInstance("SHA-256").digest(value);
	}

	private static String newEmail() {
		return "invitee-" + UUID.randomUUID() + "@example.com";
	}

	private Account createAccount(String displayName) {
		var email = newEmail();
		var id = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				email, displayName);
		jdbcTemplate.update("INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, ?)", id,
				passwordEncoder.encode(PASSWORD));
		return new Account(id, email);
	}

	private Account createMember(OrganizationRef organization, String displayName, MembershipRole role) {
		var account = createAccount(displayName);
		addMembership(organization, account.id(), role);
		return account;
	}

	private boolean accountExists(String email) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM identity.users WHERE email_normalized = ?",
				Integer.class, email) > 0;
	}

	private OrganizationRef createOrganization(String name, OrganizationStatus status) {
		var id = transactionTemplate.execute(transaction -> {
			var organization = organizations.save(new Organization("org-" + UUID.randomUUID(), name, status));
			organizationContext.bind(organization.getId());
			return organization.getId();
		});
		return new OrganizationRef(id);
	}

	private void setOrganizationStatus(OrganizationRef organization, OrganizationStatus status) {
		inOrganization(organization, () -> jdbcTemplate.update(
				"UPDATE organizations.organizations SET status = ? WHERE id = ?", status.name(), organization.id()));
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

	private int membershipCount(OrganizationRef organization, UUID userId) {
		return transactionTemplate.execute(transaction -> {
			organizationContext.bind(organization.id());
			return jdbcTemplate.queryForObject(
					"SELECT count(*) FROM organizations.organization_memberships WHERE organization_id = ? AND user_id = ?",
					Integer.class, organization.id(), userId);
		});
	}

	/** Moves the invitation into the past, as if its time to live had run out. */
	private void expire(OrganizationRef organization, String invitationId) {
		inOrganization(organization, () -> jdbcTemplate.update("""
				UPDATE organizations.organization_invitations
				SET created_at = now() - interval '8 days', expires_at = now() - interval '1 day'
				WHERE id = ?::uuid""", invitationId));
	}

	private String invitationStatus(OrganizationRef organization, String invitationId) {
		return transactionTemplate.execute(transaction -> {
			organizationContext.bind(organization.id());
			return jdbcTemplate.queryForObject(
					"SELECT status FROM organizations.organization_invitations WHERE id = ?::uuid", String.class,
					invitationId);
		});
	}

	private byte[] storedTokenHash(OrganizationRef organization, String invitationId) {
		return transactionTemplate.execute(transaction -> {
			organizationContext.bind(organization.id());
			return jdbcTemplate.queryForObject(
					"SELECT token_hash FROM organizations.organization_invitations WHERE id = ?::uuid", byte[].class,
					invitationId);
		});
	}

	private void inOrganization(OrganizationRef organization, Runnable work) {
		transactionTemplate.executeWithoutResult(transaction -> {
			organizationContext.bind(organization.id());
			work.run();
		});
	}

	private MockHttpSession signIn(Account account) throws Exception {
		return signIn(account, PASSWORD);
	}

	private MockHttpSession signIn(Account account, String password) throws Exception {
		var result = mockMvc.perform(post("/api/auth/login").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(account.email(), password)))
			.andExpect(status().isOk())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}
}
