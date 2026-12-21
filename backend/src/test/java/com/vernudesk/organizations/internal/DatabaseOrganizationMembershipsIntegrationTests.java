package com.vernudesk.organizations.internal;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;
import com.vernudesk.organizations.ActiveMembership;
import com.vernudesk.organizations.OrganizationMemberships;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The {@link OrganizationMemberships} contract (VD-S2-03): active memberships of the bound organization only. */
@SpringBootTest
class DatabaseOrganizationMembershipsIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private OrganizationMemberships lookup;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private OrganizationDatabaseContext organizationContext;

	@Autowired
	private OrganizationRepository organizations;

	@Autowired
	private OrganizationMembershipRepository memberships;

	@Test
	void findsAnActiveMembershipOfTheBoundOrganization() {
		var organizationId = createOrganization();
		var userId = createUser();
		var membershipId = addMembership(organizationId, userId, MembershipRole.AGENT);

		var found = inOrganization(organizationId, () -> lookup.findActive(organizationId, membershipId));

		assertEquals(Optional.of(new ActiveMembership(membershipId, userId, organizationId, "AGENT")), found);
	}

	@Test
	void disabledMembershipsAreNotFound() {
		var organizationId = createOrganization();
		var membershipId = addMembership(organizationId, createUser(), MembershipRole.ADMIN);
		transactionTemplate.executeWithoutResult(status -> {
			organizationContext.bind(organizationId);
			memberships.findById(membershipId).orElseThrow().disable();
		});

		assertTrue(inOrganization(organizationId, () -> lookup.findActive(organizationId, membershipId)).isEmpty());
	}

	@Test
	void anotherOrganizationsMembershipIsNotFound() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var betaMembership = addMembership(beta, createUser(), MembershipRole.AGENT);

		assertTrue(inOrganization(alpha, () -> lookup.findActive(alpha, betaMembership)).isEmpty(),
				"asking within Alpha's organization");
		assertTrue(inOrganization(alpha, () -> lookup.findActive(beta, betaMembership)).isEmpty(),
				"asking for Beta explicitly while Alpha's context is bound");
		assertTrue(transactionTemplate.execute(status -> lookup.findActive(beta, betaMembership)).isEmpty(),
				"without any organization context");
	}

	@Test
	void displayNamesCoverActiveAndDisabledMembershipsOfTheOrganizationOnly() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var ana = addMembership(alpha, createUser("Ana Agent"), MembershipRole.AGENT);
		var carl = addMembership(alpha, createUser("Carl Customer"), MembershipRole.CUSTOMER);
		var gone = addMembership(alpha, createUser("Gone Agent"), MembershipRole.AGENT);
		transactionTemplate.executeWithoutResult(status -> {
			organizationContext.bind(alpha);
			memberships.findById(gone).orElseThrow().disable();
		});
		var betaMember = addMembership(beta, createUser("Beta Member"), MembershipRole.OWNER);

		var names = inOrganization(alpha,
				() -> lookup.displayNames(alpha, List.of(ana, carl, gone, betaMember, UUID.randomUUID(), ana)));

		assertEquals(Map.of(ana, "Ana Agent", carl, "Carl Customer", gone, "Gone Agent"), names);
		assertEquals(Map.of(), inOrganization(alpha, () -> lookup.displayNames(beta, List.of(betaMember))),
				"another organization's names are not visible from Alpha's context");
		assertEquals(Map.of(), inOrganization(alpha, () -> lookup.displayNames(alpha, List.of())));
	}

	@Test
	void requiresAnActiveTransaction() {
		var organizationId = createOrganization();
		var membershipId = addMembership(organizationId, createUser(), MembershipRole.AGENT);

		assertThrows(IllegalTransactionStateException.class, () -> lookup.findActive(organizationId, membershipId));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private <T> T inOrganization(UUID organizationId, Supplier<T> work) {
		return transactionTemplate.execute(status -> {
			organizationContext.bind(organizationId);
			return work.get();
		});
	}

	private UUID createUser() {
		return createUser("Test account");
	}

	private UUID createUser(String displayName) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id",
				UUID.class, "account-" + UUID.randomUUID() + "@example.com", displayName);
	}

	private UUID createOrganization() {
		return transactionTemplate.execute(status -> {
			var organization = organizations
				.save(new Organization("org-" + UUID.randomUUID(), "Organization", OrganizationStatus.ACTIVE));
			organizationContext.bind(organization.getId());
			return organization.getId();
		});
	}

	private UUID addMembership(UUID organizationId, UUID userId, MembershipRole role) {
		return transactionTemplate.execute(status -> {
			organizationContext.bind(organizationId);
			return memberships.save(new OrganizationMembership(organizationId, userId, role)).getId();
		});
	}
}
