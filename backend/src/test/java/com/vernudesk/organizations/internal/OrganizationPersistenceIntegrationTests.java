package com.vernudesk.organizations.internal;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JPA entities of the organizations module (VD-S1-02) over row-level security: the context bound
 * with {@link OrganizationDatabaseContext} applies to the same connection Hibernate uses.
 * The context starting at all also proves that every entity matches the Flyway schema
 * ({@code spring.jpa.hibernate.ddl-auto=validate}).
 */
@SpringBootTest
class OrganizationPersistenceIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private OrganizationDatabaseContext organizationContext;

	@Autowired
	private OrganizationRepository organizations;

	@Autowired
	private OrganizationMembershipRepository memberships;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Test
	void persistsOrganizationWithUuidVersion7AfterBindingItsContext() {
		var id = transactionTemplate.execute(status -> {
			var organization = organizations.save(new Organization(uniqueSlug(), "Acme", OrganizationStatus.ACTIVE));
			// Hibernate assigns the id on persist and inserts on flush, so the context can be bound in between.
			organizationContext.bind(organization.getId());
			return organization.getId();
		});

		assertEquals(7, id.version());
		var found = transactionTemplate.execute(status -> {
			organizationContext.bind(id);
			return organizations.findById(id).orElseThrow();
		});
		assertEquals("Acme", found.getName());
		assertEquals(OrganizationStatus.ACTIVE, found.getStatus());
	}

	@Test
	void repositoriesOnlySeeTheBoundOrganization() {
		var organizationA = createOrganization();
		var organizationB = createOrganization();
		var user = createUser();
		addMembership(organizationA, user, MembershipRole.AGENT);
		addMembership(organizationB, user, MembershipRole.CUSTOMER);

		var visibleOrganizations = transactionTemplate.execute(status -> {
			organizationContext.bind(organizationA);
			return organizations.findAll().stream().map(Organization::getId).toList();
		});
		var visibleRoles = transactionTemplate.execute(status -> {
			organizationContext.bind(organizationA);
			return memberships.findByUserId(user).stream().map(OrganizationMembership::getRole).toList();
		});
		var organizationBWithoutContext = transactionTemplate.execute(status -> organizations.findById(organizationB));

		assertEquals(List.of(organizationA), visibleOrganizations);
		assertEquals(List.of(MembershipRole.AGENT), visibleRoles);
		assertTrue(organizationBWithoutContext.isEmpty());
	}

	@Test
	void userContextListsAllOwnMembershipsThroughJpa() {
		var user = createUser();
		var organizationA = createOrganization();
		var organizationB = createOrganization();
		addMembership(organizationA, user, MembershipRole.AGENT);
		addMembership(organizationB, user, MembershipRole.CUSTOMER);
		addMembership(organizationB, createUser(), MembershipRole.OWNER);

		var roles = transactionTemplate.execute(status -> {
			jdbcTemplate.queryForObject("SELECT set_config('app.current_user_id', ?, true)", String.class,
					user.toString());
			return memberships.findAll().stream().map(OrganizationMembership::getRole).sorted().toList();
		});

		assertEquals(List.of(MembershipRole.AGENT, MembershipRole.CUSTOMER), roles);
	}

	@Test
	void disablingAMembershipKeepsTheGlobalAccount() {
		var organization = createOrganization();
		var user = createUser();
		var membershipId = addMembership(organization, user, MembershipRole.AGENT);

		transactionTemplate.executeWithoutResult(status -> {
			organizationContext.bind(organization);
			memberships.findById(membershipId).orElseThrow().disable();
		});

		var membershipStatus = transactionTemplate.execute(status -> {
			organizationContext.bind(organization);
			return memberships.findById(membershipId).orElseThrow().getStatus();
		});
		assertEquals(MembershipStatus.DISABLED, membershipStatus);
		assertEquals(1, jdbcTemplate.queryForObject("SELECT count(*) FROM identity.users WHERE id = ?", Integer.class,
				user));
	}

	private UUID createOrganization() {
		return transactionTemplate.execute(status -> {
			var organization = organizations.save(new Organization(uniqueSlug(), "Test", OrganizationStatus.ACTIVE));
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

	private UUID createUser() {
		return jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, 'Member') RETURNING id",
				UUID.class, "member-" + UUID.randomUUID() + "@example.com");
	}

	private static String uniqueSlug() {
		return "org-" + UUID.randomUUID();
	}
}
