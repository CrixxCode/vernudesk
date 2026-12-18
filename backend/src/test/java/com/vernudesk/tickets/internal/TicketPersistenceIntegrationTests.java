package com.vernudesk.tickets.internal;

import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JPA mapping of {@link Ticket} and {@link TicketComment} under row-level security (VD-S2-01):
 * the repositories only see the organization bound to the transaction.
 */
@SpringBootTest
class TicketPersistenceIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private TicketRepository tickets;

	@Autowired
	private TicketCommentRepository comments;

	@Test
	void savesATicketWithItsDefaultsAndReadsItBack() {
		var alpha = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");

		var id = inOrganization(alpha, () -> tickets.saveAndFlush(
				new Ticket(alpha, customer, "Cannot sign in", "The page keeps loading.", TicketPriority.HIGH)).getId());

		var saved = inOrganization(alpha, () -> tickets.findById(id).orElseThrow());
		assertEquals(7, saved.getId().version());
		assertEquals(TicketStatus.NEW, saved.getStatus());
		assertEquals(TicketPriority.HIGH, saved.getPriority());
		assertEquals(customer, saved.getRequesterMembershipId());
		assertNull(saved.getAssigneeMembershipId());
		assertNotNull(saved.getCreatedAt());
		assertNotNull(saved.getUpdatedAt());
	}

	@Test
	void commentsAreListedInOrderForTheirTicketOnly() {
		var alpha = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");
		var agent = createMembership(alpha, "AGENT");
		var ticket = inOrganization(alpha, () -> tickets.saveAndFlush(
				new Ticket(alpha, customer, "Invoice", "Wrong amount.", TicketPriority.MEDIUM)).getId());
		var other = inOrganization(alpha, () -> tickets.saveAndFlush(
				new Ticket(alpha, customer, "Other", "Another request.", TicketPriority.LOW)).getId());

		inOrganization(alpha, () -> {
			comments.saveAndFlush(new TicketComment(alpha, ticket, agent, CommentVisibility.INTERNAL, "Check billing."));
			comments.saveAndFlush(new TicketComment(alpha, ticket, agent, CommentVisibility.PUBLIC, "Fixed, sorry."));
			comments.saveAndFlush(new TicketComment(alpha, other, customer, CommentVisibility.PUBLIC, "Unrelated."));
			return null;
		});

		var thread = inOrganization(alpha, () -> comments.findByOrganizationIdAndTicketIdOrderByCreatedAt(alpha, ticket));
		assertEquals(2, thread.size());
		assertEquals(CommentVisibility.INTERNAL, thread.get(0).getVisibility());
		assertEquals("Fixed, sorry.", thread.get(1).getBody());
	}

	@Test
	void repositoriesOnlySeeTheBoundOrganization() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");
		var ticket = inOrganization(alpha, () -> tickets.saveAndFlush(
				new Ticket(alpha, customer, "Alpha only", "Private to Alpha.", TicketPriority.LOW)).getId());

		assertTrue(inOrganization(beta, () -> tickets.findById(ticket)).isEmpty());
		assertTrue(inOrganization(beta, () -> tickets.findByOrganizationIdOrderByCreatedAtDesc(alpha)).isEmpty(),
				"even asking for Alpha's id explicitly, Beta's context returns nothing");
		assertEquals(1, inOrganization(alpha, () -> tickets.findByOrganizationIdOrderByCreatedAtDesc(alpha)).size());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private UUID createOrganization() {
		return transactionTemplate.execute(transaction -> {
			var id = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
			bind(id);
			jdbcTemplate.update("INSERT INTO organizations.organizations (id, slug, name, status) VALUES (?, ?, ?, 'ACTIVE')",
					id, "org-" + UUID.randomUUID(), "Organization");
			return id;
		});
	}

	private UUID createMembership(UUID organizationId, String role) {
		var userId = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				"member-" + UUID.randomUUID() + "@example.com", "Member");
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, ?) RETURNING id""", UUID.class, organizationId, userId, role));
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
