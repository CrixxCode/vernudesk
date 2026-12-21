package com.vernudesk.organizations.internal;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;
import com.vernudesk.identity.CurrentAccount;
import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationAccessDeniedException;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationNotFoundException;
import com.vernudesk.organizations.OrganizationPermission;

import static com.vernudesk.organizations.OrganizationPermission.KNOWLEDGE_MANAGE;
import static com.vernudesk.organizations.OrganizationPermission.MEMBERS_READ;
import static com.vernudesk.organizations.OrganizationPermission.ORGANIZATION_READ;
import static com.vernudesk.organizations.OrganizationPermission.TICKETS_READ_ALL;
import static com.vernudesk.organizations.OrganizationPermission.TICKETS_READ_OWN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * The {@link OrganizationAccess} contract (VD-S1-07): what it returns and which database context
 * it leaves behind, on success and on failure.
 */
@SpringBootTest
class DatabaseOrganizationAccessIntegrationTests {

	private static final String CURRENT_ORGANIZATION = "SELECT public.current_organization_id()";
	private static final String CURRENT_USER = "SELECT public.current_user_id()";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@MockitoBean
	private CurrentAccount currentAccount;

	@Autowired
	private OrganizationAccess access;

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
	void returnsTheMemberAndBindsOnlyTheOrganizationContext() {
		var userId = createUser();
		var organizationId = createOrganization();
		addMembership(organizationId, userId, MembershipRole.AGENT);
		signedInAs(userId);

		var outcome = transactionTemplate.execute(status -> {
			var member = access.require(organizationId, TICKETS_READ_ALL);
			return new Outcome(member, jdbcTemplate.queryForObject(CURRENT_ORGANIZATION, UUID.class),
					jdbcTemplate.queryForObject(CURRENT_USER, UUID.class));
		});

		assertEquals(userId, outcome.member().userId());
		assertEquals(organizationId, outcome.member().organizationId());
		assertEquals("AGENT", outcome.member().role());
		assertTrue(outcome.member().has(MEMBERS_READ));
		assertFalse(outcome.member().has(KNOWLEDGE_MANAGE));
		assertFalse(outcome.member().has(TICKETS_READ_OWN));
		assertEquals(organizationId, outcome.organizationContext());
		assertNull(outcome.userContext(), "the user context is cleared once the organization is bound");
		assertNull(transactionTemplate.execute(status -> jdbcTemplate.queryForObject(CURRENT_ORGANIZATION,
				UUID.class)), "the organization context must not outlive the transaction");
	}

	@Test
	void customerGetsOnlyTheCustomerPermissions() {
		var userId = createUser();
		var organizationId = createOrganization();
		addMembership(organizationId, userId, MembershipRole.CUSTOMER);
		signedInAs(userId);

		var member = transactionTemplate.execute(status -> access.require(organizationId, ORGANIZATION_READ));

		assertEquals(EnumSet.of(ORGANIZATION_READ, OrganizationPermission.TICKETS_CREATE, TICKETS_READ_OWN,
				OrganizationPermission.TICKET_COMMENTS_CREATE_PUBLIC, OrganizationPermission.TICKET_ATTACHMENTS_UPLOAD,
				OrganizationPermission.TICKET_ATTACHMENTS_DOWNLOAD, OrganizationPermission.KNOWLEDGE_READ_SHARED,
				OrganizationPermission.ASSISTANT_USE), EnumSet.copyOf(member.permissions()));
	}

	@Test
	void deniedRequestsBindNoOrganization() {
		var userId = createUser();
		var memberOf = createOrganization();
		var foreign = createOrganization();
		addMembership(memberOf, userId, MembershipRole.CUSTOMER);
		addMembership(foreign, createUser(), MembershipRole.OWNER);
		signedInAs(userId);

		var afterForbidden = transactionTemplate.execute(status -> {
			assertThrows(OrganizationAccessDeniedException.class, () -> access.require(memberOf, MEMBERS_READ));
			status.setRollbackOnly(); // a denied check marks the request's transaction for rollback
			return jdbcTemplate.queryForObject(CURRENT_ORGANIZATION, UUID.class);
		});
		var afterNotFound = transactionTemplate.execute(status -> {
			assertThrows(OrganizationNotFoundException.class, () -> access.require(foreign, ORGANIZATION_READ));
			status.setRollbackOnly();
			return jdbcTemplate.queryForObject(CURRENT_ORGANIZATION, UUID.class);
		});

		assertNull(afterForbidden);
		assertNull(afterNotFound);
	}

	@Test
	void requireAnyAcceptsAnyOneOfThePermissions() {
		var customerId = createUser();
		var agentId = createUser();
		var organizationId = createOrganization();
		addMembership(organizationId, customerId, MembershipRole.CUSTOMER);
		addMembership(organizationId, agentId, MembershipRole.AGENT);

		signedInAs(customerId);
		var customer = transactionTemplate.execute(status -> new Outcome(
				access.requireAny(organizationId, TICKETS_READ_ALL, TICKETS_READ_OWN),
				jdbcTemplate.queryForObject(CURRENT_ORGANIZATION, UUID.class), null));
		signedInAs(agentId);
		var agent = transactionTemplate
			.execute(status -> access.requireAny(organizationId, TICKETS_READ_ALL, TICKETS_READ_OWN));

		assertEquals("CUSTOMER", customer.member().role());
		assertTrue(customer.member().has(TICKETS_READ_OWN));
		assertFalse(customer.member().has(TICKETS_READ_ALL));
		assertEquals(organizationId, customer.organizationContext());
		assertTrue(agent.has(TICKETS_READ_ALL));
		assertFalse(agent.has(TICKETS_READ_OWN));
	}

	@Test
	void requireAnyDeniesWhenTheRoleHasNoneOfThePermissions() {
		var userId = createUser();
		var memberOf = createOrganization();
		var foreign = createOrganization();
		addMembership(memberOf, userId, MembershipRole.CUSTOMER);
		addMembership(foreign, createUser(), MembershipRole.OWNER);
		signedInAs(userId);

		var afterForbidden = transactionTemplate.execute(status -> {
			assertThrows(OrganizationAccessDeniedException.class,
					() -> access.requireAny(memberOf, MEMBERS_READ, KNOWLEDGE_MANAGE, TICKETS_READ_ALL));
			status.setRollbackOnly();
			return jdbcTemplate.queryForObject(CURRENT_ORGANIZATION, UUID.class);
		});
		transactionTemplate.executeWithoutResult(status -> {
			assertThrows(OrganizationNotFoundException.class,
					() -> access.requireAny(foreign, TICKETS_READ_ALL, TICKETS_READ_OWN));
			status.setRollbackOnly();
		});

		assertNull(afterForbidden);
		assertThrows(IllegalTransactionStateException.class,
				() -> access.requireAny(memberOf, TICKETS_READ_ALL, TICKETS_READ_OWN));
	}

	@Test
	void anonymousRequestsAreRejected() {
		var organizationId = createOrganization();
		when(currentAccount.userId()).thenReturn(Optional.empty());

		transactionTemplate.executeWithoutResult(status -> {
			assertThrows(AuthenticationCredentialsNotFoundException.class,
					() -> access.require(organizationId, ORGANIZATION_READ));
			status.setRollbackOnly();
		});
	}

	@Test
	void requiresAnActiveTransaction() {
		var userId = createUser();
		var organizationId = createOrganization();
		addMembership(organizationId, userId, MembershipRole.OWNER);
		signedInAs(userId);

		assertThrows(IllegalTransactionStateException.class, () -> access.require(organizationId, ORGANIZATION_READ));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Outcome(OrganizationMember member, UUID organizationContext,
			UUID userContext) {
	}

	private void signedInAs(UUID userId) {
		when(currentAccount.userId()).thenReturn(Optional.of(userId));
	}

	private UUID createUser() {
		return jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, 'Test account') RETURNING id",
				UUID.class, "account-" + UUID.randomUUID() + "@example.com");
	}

	private UUID createOrganization() {
		return transactionTemplate.execute(status -> {
			var organization = organizations
				.save(new Organization("org-" + UUID.randomUUID(), "Organization", OrganizationStatus.ACTIVE));
			organizationContext.bind(organization.getId());
			return organization.getId();
		});
	}

	private void addMembership(UUID organizationId, UUID userId, MembershipRole role) {
		transactionTemplate.executeWithoutResult(status -> {
			organizationContext.bind(organizationId);
			memberships.save(new OrganizationMembership(organizationId, userId, role));
		});
	}
}
