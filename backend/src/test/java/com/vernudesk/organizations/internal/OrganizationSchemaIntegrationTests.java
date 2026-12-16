package com.vernudesk.organizations.internal;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Organizations, memberships and invitations (VD-S1-02): constraints and row-level security,
 * checked as the application role. Every test creates its own organizations and users, so the
 * tests are independent of each other and of the data left by other test classes.
 */
@SpringBootTest
class OrganizationSchemaIntegrationTests {

	private static final String USER_SETTING = "app.current_user_id";
	private static final SecureRandom RANDOM = new SecureRandom();

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private OrganizationDatabaseContext organizationContext;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	// --- Memberships -------------------------------------------------------------------------

	@Test
	void sameAccountHasDifferentRolesInTwoOrganizations() {
		var user = createUser();
		var organizationA = createOrganization();
		var organizationB = createOrganization();
		addMembership(organizationA, user, "AGENT", "ACTIVE");
		addMembership(organizationB, user, "CUSTOMER", "ACTIVE");

		var roleInA = inOrganization(organizationA, () -> roleOf(user));
		var roleInB = inOrganization(organizationB, () -> roleOf(user));

		assertEquals("AGENT", roleInA);
		assertEquals("CUSTOMER", roleInB);
	}

	@Test
	void rejectsSecondMembershipOfSameAccountInSameOrganization() {
		var user = createUser();
		var organization = createOrganization();
		addMembership(organization, user, "AGENT", "ACTIVE");

		assertViolates("uq_organization_memberships_org_user",
				() -> addMembership(organization, user, "CUSTOMER", "ACTIVE"));
	}

	@Test
	void rejectsUnknownRoleStatusAndUser() {
		var organization = createOrganization();

		assertViolates("fk_organization_memberships_role",
				() -> addMembership(organization, createUser(), "SUPERADMIN", "ACTIVE"));
		// A platform role exists in the catalog but not in the organization scope (V5).
		assertViolates("fk_organization_memberships_role",
				() -> addMembership(organization, createUser(), "PLATFORM_OPERATOR", "ACTIVE"));
		assertViolates("ck_organization_memberships_status",
				() -> addMembership(organization, createUser(), "AGENT", "DELETED"));
		assertViolates("fk_organization_memberships_user",
				() -> addMembership(organization, UUID.randomUUID(), "AGENT", "ACTIVE"));
	}

	@Test
	void allowsOnlyOneActiveOwnerPerOrganization() {
		var organization = createOrganization();
		var firstOwner = addMembership(organization, createUser(), "OWNER", "ACTIVE");
		var secondOwner = createUser();

		assertViolates("uq_organization_memberships_active_owner",
				() -> addMembership(organization, secondOwner, "OWNER", "ACTIVE"));

		inOrganization(organization, () -> jdbcTemplate.update(
				"UPDATE organizations.organization_memberships SET status = 'DISABLED' WHERE id = ?", firstOwner));
		addMembership(organization, secondOwner, "OWNER", "ACTIVE");

		var activeOwners = inOrganization(organization, () -> jdbcTemplate.queryForObject("""
				SELECT count(*) FROM organizations.organization_memberships
				WHERE role = 'OWNER' AND status = 'ACTIVE'""", Integer.class));
		assertEquals(1, activeOwners);
	}

	@Test
	void ownersOfDifferentOrganizationsDoNotConflict() {
		var user = createUser();
		addMembership(createOrganization(), user, "OWNER", "ACTIVE");
		addMembership(createOrganization(), user, "OWNER", "ACTIVE");
	}

	// --- Organizations -----------------------------------------------------------------------

	@Test
	void slugMustBeUniqueAndWellFormed() {
		var slug = uniqueSlug();
		createOrganization(slug);

		assertViolates("uq_organizations_slug", () -> createOrganization(slug));
		assertViolates("ck_organizations_slug", () -> createOrganization("Not A Slug"));
		assertViolates("ck_organizations_slug", () -> createOrganization("-leading-hyphen"));
	}

	// --- Invitations -------------------------------------------------------------------------

	@Test
	void allowsOnlyOnePendingInvitationPerEmailAndOrganization() {
		var organization = createOrganization();
		var email = uniqueEmail();
		var first = invite(organization, email, null);

		assertViolates("uq_organization_invitations_pending_email", () -> invite(organization, email, null));

		inOrganization(organization, () -> jdbcTemplate.update("""
				UPDATE organizations.organization_invitations
				SET status = 'ACCEPTED', accepted_at = now()
				WHERE id = ?""", first));
		invite(organization, email, null);
		invite(createOrganization(), email, null);
	}

	@Test
	void tokenHashIsUniqueAcrossOrganizations() {
		var tokenHash = randomTokenHash();
		inviteWithTokenHash(createOrganization(), tokenHash);

		assertViolates("uq_organization_invitations_token_hash",
				() -> inviteWithTokenHash(createOrganization(), tokenHash));
		assertViolates("ck_organization_invitations_token_hash",
				() -> inviteWithTokenHash(createOrganization(), new byte[16]));
	}

	@Test
	void inviterMustBeMembershipOfTheSameOrganization() {
		var organizationA = createOrganization();
		var organizationB = createOrganization();
		var adminOfA = addMembership(organizationA, createUser(), "ADMIN", "ACTIVE");
		var adminOfB = addMembership(organizationB, createUser(), "ADMIN", "ACTIVE");

		invite(organizationA, uniqueEmail(), adminOfA);
		assertViolates("fk_organization_invitations_invited_by", () -> invite(organizationA, uniqueEmail(), adminOfB));
	}

	@Test
	void acceptedStatusAndAcceptedAtGoTogether() {
		var organization = createOrganization();
		var invitation = invite(organization, uniqueEmail(), null);

		assertViolates("ck_organization_invitations_accepted", () -> inOrganization(organization,
				() -> jdbcTemplate.update(
						"UPDATE organizations.organization_invitations SET status = 'ACCEPTED' WHERE id = ?",
						invitation)));
		assertViolates("ck_organization_invitations_accepted", () -> inOrganization(organization,
				() -> jdbcTemplate.update(
						"UPDATE organizations.organization_invitations SET accepted_at = now() WHERE id = ?",
						invitation)));
	}

	@Test
	void rejectsInvitationThatIsAlreadyExpiredOrHasUnknownRole() {
		var organization = createOrganization();

		assertViolates("ck_organization_invitations_expiry", () -> inOrganization(organization,
				() -> jdbcTemplate.update("""
						INSERT INTO organizations.organization_invitations
						    (organization_id, email_normalized, role, token_hash, expires_at)
						VALUES (?, ?, 'AGENT', ?, now() - interval '1 minute')""",
						organization, uniqueEmail(), randomTokenHash())));
		assertViolates("fk_organization_invitations_role", () -> inOrganization(organization,
				() -> jdbcTemplate.update("""
						INSERT INTO organizations.organization_invitations
						    (organization_id, email_normalized, role, token_hash, expires_at)
						VALUES (?, ?, 'PLATFORM_OPERATOR', ?, now() + interval '7 days')""",
						organization, uniqueEmail(), randomTokenHash())));
	}

	// --- Row-level security: organization context --------------------------------------------

	@Test
	void organizationContextOnlyExposesRowsOfThatOrganization() {
		var organizationA = createOrganization();
		var organizationB = createOrganization();
		var user = createUser();
		addMembership(organizationA, user, "AGENT", "ACTIVE");
		addMembership(organizationB, user, "CUSTOMER", "ACTIVE");
		invite(organizationA, uniqueEmail(), null);
		invite(organizationB, uniqueEmail(), null);

		var visibleInA = inOrganization(organizationA, () -> List.of(
				distinctOrganizationIds("SELECT id FROM organizations.organizations"),
				distinctOrganizationIds("SELECT organization_id FROM organizations.organization_memberships"),
				distinctOrganizationIds("SELECT organization_id FROM organizations.organization_invitations")));

		visibleInA.forEach(ids -> assertEquals(List.of(organizationA), ids));
	}

	@Test
	void returnsNoRowsWithoutAnyContext() {
		var organization = createOrganization();
		addMembership(organization, createUser(), "ADMIN", "ACTIVE");
		invite(organization, uniqueEmail(), null);

		var counts = transactionTemplate.execute(status -> List.of(
				count("organizations.organizations"),
				count("organizations.organization_memberships"),
				count("organizations.organization_invitations")));

		assertEquals(List.of(0, 0, 0), counts);
	}

	@Test
	void rejectsWritesIntoAnotherOrganization() {
		var organizationA = createOrganization();
		var organizationB = createOrganization();
		var user = createUser();
		var membershipInB = addMembership(organizationB, user, "AGENT", "ACTIVE");

		assertRowLevelSecurityViolation(() -> inOrganization(organizationA,
				() -> jdbcTemplate.update("""
						INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
						VALUES (?, ?, 'ADMIN')""", organizationB, createUser())));
		assertRowLevelSecurityViolation(() -> inOrganization(organizationA,
				() -> insertInvitation(organizationB, uniqueEmail(), null, randomTokenHash())));

		var affected = inOrganization(organizationA, () -> jdbcTemplate.update(
				"UPDATE organizations.organization_memberships SET role = 'OWNER' WHERE id = ?", membershipInB)
				+ jdbcTemplate.update("UPDATE organizations.organizations SET name = 'Hijacked' WHERE id = ?",
						organizationB)
				+ jdbcTemplate.update("DELETE FROM organizations.organization_memberships WHERE id = ?",
						membershipInB));
		assertEquals(0, affected);
		assertEquals("AGENT", inOrganization(organizationB, () -> roleOf(user)));
	}

	// --- Row-level security: user context ----------------------------------------------------

	@Test
	void userContextExposesOnlyOwnMembershipsAndActiveOrganizations() {
		var user = createUser();
		var colleague = createUser();
		var activeOrganization = createOrganization();
		var disabledOrganization = createOrganization();
		var foreignOrganization = createOrganization();
		addMembership(activeOrganization, user, "AGENT", "ACTIVE");
		addMembership(activeOrganization, colleague, "ADMIN", "ACTIVE");
		addMembership(disabledOrganization, user, "CUSTOMER", "DISABLED");
		addMembership(foreignOrganization, colleague, "OWNER", "ACTIVE");
		invite(activeOrganization, uniqueEmail(), null);

		var result = asUser(user, () -> List.of(
				jdbcTemplate.queryForList("SELECT DISTINCT user_id FROM organizations.organization_memberships",
						UUID.class),
				jdbcTemplate.queryForList("""
						SELECT organization_id FROM organizations.organization_memberships
						ORDER BY organization_id""", UUID.class),
				jdbcTemplate.queryForList("SELECT id FROM organizations.organizations", UUID.class),
				jdbcTemplate.queryForList("SELECT id FROM organizations.organization_invitations", UUID.class)));

		assertEquals(List.of(user), result.get(0));
		assertEquals(sorted(activeOrganization, disabledOrganization), result.get(1));
		assertEquals(List.of(activeOrganization), result.get(2));
		assertEquals(List.of(), result.get(3));
	}

	@Test
	void userContextDoesNotAllowWrites() {
		var user = createUser();
		var organization = createOrganization();
		var membership = addMembership(organization, user, "CUSTOMER", "ACTIVE");
		// Created beforehand: creating it inside asUser would join that transaction and bind its context.
		var otherOrganization = createOrganization();

		var affected = asUser(user, () -> jdbcTemplate.update(
				"UPDATE organizations.organization_memberships SET role = 'OWNER' WHERE id = ?", membership)
				+ jdbcTemplate.update("UPDATE organizations.organizations SET name = 'Renamed' WHERE id = ?",
						organization)
				+ jdbcTemplate.update("DELETE FROM organizations.organization_memberships WHERE id = ?", membership));

		assertEquals(0, affected);
		assertRowLevelSecurityViolation(() -> asUser(user, () -> jdbcTemplate.update("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, 'ADMIN')""", otherOrganization, user)));
		assertEquals("CUSTOMER", inOrganization(organization, () -> roleOf(user)));
	}

	@Test
	void userContextDoesNotOutliveItsTransaction() throws SQLException {
		try (var connection = TestDatabase.appConnection()) {
			connection.setAutoCommit(false);
			try (var statement = connection.prepareStatement("SELECT set_config(?, ?, true)")) {
				statement.setString(1, USER_SETTING);
				statement.setString(2, UUID.randomUUID().toString());
				statement.execute();
			}
			connection.commit();

			try (var statement = connection.createStatement();
					var result = statement.executeQuery("SELECT public.current_user_id()")) {
				result.next();
				assertNull(result.getObject(1));
			}
			connection.rollback();
		}
	}

	// --- Helpers -----------------------------------------------------------------------------

	private <T> T inOrganization(UUID organizationId, Supplier<T> action) {
		return transactionTemplate.execute(status -> {
			organizationContext.bind(organizationId);
			return action.get();
		});
	}

	private <T> T asUser(UUID userId, Supplier<T> action) {
		return transactionTemplate.execute(status -> {
			jdbcTemplate.queryForObject("SELECT set_config(?, ?, true)", String.class, USER_SETTING, userId.toString());
			return action.get();
		});
	}

	private UUID createUser() {
		return jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, 'Test user') RETURNING id",
				UUID.class, uniqueEmail());
	}

	private UUID createOrganization() {
		return createOrganization(uniqueSlug());
	}

	/** The tenant policy only accepts the row whose id is the bound organization, so the id comes first. */
	private UUID createOrganization(String slug) {
		var id = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
		return inOrganization(id, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organizations (id, slug, name, status)
				VALUES (?, ?, 'Test organization', 'ACTIVE') RETURNING id""", UUID.class, id, slug));
	}

	private UUID addMembership(UUID organizationId, UUID userId, String role, String status) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role, status)
				VALUES (?, ?, ?, ?) RETURNING id""", UUID.class, organizationId, userId, role, status));
	}

	private UUID invite(UUID organizationId, String email, UUID invitedBy) {
		return inOrganization(organizationId, () -> insertInvitation(organizationId, email, invitedBy, randomTokenHash()));
	}

	private UUID inviteWithTokenHash(UUID organizationId, byte[] tokenHash) {
		return inOrganization(organizationId, () -> insertInvitation(organizationId, uniqueEmail(), null, tokenHash));
	}

	/** Runs in the caller's transaction, so callers choose which organization context applies. */
	private UUID insertInvitation(UUID organizationId, String email, UUID invitedBy, byte[] tokenHash) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_invitations
				    (organization_id, email_normalized, role, invited_by_membership_id, token_hash, expires_at)
				VALUES (?, ?, 'AGENT', ?, ?, ?) RETURNING id""", UUID.class, organizationId, email, invitedBy,
				tokenHash, OffsetDateTime.now().plusDays(7));
	}

	private String roleOf(UUID userId) {
		return jdbcTemplate.queryForObject(
				"SELECT role FROM organizations.organization_memberships WHERE user_id = ?", String.class, userId);
	}

	private List<UUID> distinctOrganizationIds(String query) {
		return jdbcTemplate.queryForList("SELECT DISTINCT * FROM (" + query + ") AS visible", UUID.class);
	}

	private int count(String table) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

	private static List<UUID> sorted(UUID first, UUID second) {
		return first.toString().compareTo(second.toString()) < 0 ? List.of(first, second) : List.of(second, first);
	}

	private static byte[] randomTokenHash() {
		var hash = new byte[32];
		RANDOM.nextBytes(hash);
		return hash;
	}

	private static String uniqueEmail() {
		return "invitee-" + UUID.randomUUID() + "@example.com";
	}

	private static String uniqueSlug() {
		return "org-" + UUID.randomUUID();
	}

	private static void assertViolates(String constraint, Runnable action) {
		var error = assertThrows(DataAccessException.class, action::run);
		var cause = error.getMostSpecificCause().getMessage();
		assertTrue(cause.contains(constraint), cause);
	}

	private static void assertRowLevelSecurityViolation(Runnable action) {
		assertViolates("new row violates row-level security policy", action);
	}
}
