package com.vernudesk.organizations.internal;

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
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code GET /api/organizations} (VD-S1-06): the organizations of the signed-in account and its
 * role in each one, with negative cases for other accounts, disabled memberships and inactive
 * organizations.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AccountOrganizationsIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";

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

	@Test
	void sameAccountHasItsOwnRoleInEachOrganization() throws Exception {
		var account = createAccount();
		var other = createAccount();
		var organizationA = createOrganization("Alpha", OrganizationStatus.ACTIVE);
		var organizationB = createOrganization("Bravo", OrganizationStatus.ACTIVE);
		var organizationC = createOrganization("Charlie", OrganizationStatus.ACTIVE);
		addMembership(organizationA, account.id(), MembershipRole.AGENT);
		addMembership(organizationB, account.id(), MembershipRole.CUSTOMER);
		addMembership(organizationC, other.id(), MembershipRole.OWNER);

		mockMvc.perform(get("/api/organizations").session(signIn(account)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].id").value(organizationA.id().toString()))
			.andExpect(jsonPath("$[0].slug").value(organizationA.slug()))
			.andExpect(jsonPath("$[0].name").value("Alpha"))
			.andExpect(jsonPath("$[0].role").value("AGENT"))
			.andExpect(jsonPath("$[1].id").value(organizationB.id().toString()))
			.andExpect(jsonPath("$[1].role").value("CUSTOMER"));
	}

	@Test
	void anotherAccountOnlySeesItsOwnOrganizations() throws Exception {
		var account = createAccount();
		var other = createAccount();
		var shared = createOrganization("Shared", OrganizationStatus.ACTIVE);
		var foreign = createOrganization("Foreign", OrganizationStatus.ACTIVE);
		addMembership(shared, account.id(), MembershipRole.ADMIN);
		addMembership(shared, other.id(), MembershipRole.CUSTOMER);
		addMembership(foreign, account.id(), MembershipRole.OWNER);

		mockMvc.perform(get("/api/organizations").session(signIn(other)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(shared.id().toString()))
			.andExpect(jsonPath("$[0].role").value("CUSTOMER"));
	}

	@Test
	void disabledMembershipsAndInactiveOrganizationsAreNotListed() throws Exception {
		var account = createAccount();
		var active = createOrganization("Active", OrganizationStatus.ACTIVE);
		var withDisabledMembership = createOrganization("Disabled membership", OrganizationStatus.ACTIVE);
		addMembership(active, account.id(), MembershipRole.AGENT);
		disableMembership(withDisabledMembership, addMembership(withDisabledMembership, account.id(),
				MembershipRole.ADMIN));
		for (var status : new OrganizationStatus[] { OrganizationStatus.PENDING, OrganizationStatus.SUSPENDED,
				OrganizationStatus.ARCHIVED, OrganizationStatus.PENDING_DELETION }) {
			addMembership(createOrganization(status.name(), status), account.id(), MembershipRole.AGENT);
		}

		mockMvc.perform(get("/api/organizations").session(signIn(account)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(active.id().toString()));
	}

	@Test
	void accountWithoutMembershipsGetsAnEmptyList() throws Exception {
		var account = createAccount();

		mockMvc.perform(get("/api/organizations").session(signIn(account)))
			.andExpect(status().isOk())
			.andExpect(content().json("[]"));
	}

	@Test
	void identifiersSentByTheClientAreIgnored() throws Exception {
		var account = createAccount();
		var other = createAccount();
		var foreign = createOrganization("Foreign", OrganizationStatus.ACTIVE);
		addMembership(foreign, other.id(), MembershipRole.OWNER);

		mockMvc.perform(get("/api/organizations").session(signIn(account))
				.param("userId", other.id().toString())
				.param("organizationId", foreign.id().toString()))
			.andExpect(status().isOk())
			.andExpect(content().json("[]"));
	}

	@Test
	void requiresAnAuthenticatedSession() throws Exception {
		mockMvc.perform(get("/api/organizations"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	// --- Helpers -----------------------------------------------------------------------------

	private record Account(UUID id, String email) {
	}

	private record OrganizationRef(UUID id, String slug) {
	}

	private Account createAccount() {
		var email = "account-" + UUID.randomUUID() + "@example.com";
		var id = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, 'Test account') RETURNING id",
				UUID.class, email);
		jdbcTemplate.update("INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, ?)", id,
				passwordEncoder.encode(PASSWORD));
		return new Account(id, email);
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
