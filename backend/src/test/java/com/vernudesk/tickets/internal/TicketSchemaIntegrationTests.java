package com.vernudesk.tickets.internal;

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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Schema of {@code V6__tickets.sql} (VD-S2-01), exercised with the application role: constraints,
 * composite foreign keys that keep every reference inside one organization, and row-level
 * security on tickets and comments.
 */
@SpringBootTest
class TicketSchemaIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	// --- Defaults and constraints --------------------------------------------------------------

	@Test
	void aNewTicketStartsNewWithMediumPriorityAndAVersion7Id() {
		var alpha = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");

		var ticket = insertTicket(alpha, customer, null);

		var row = inOrganization(alpha, () -> jdbcTemplate.queryForMap(
				"SELECT status, priority, assignee_membership_id FROM tickets.tickets WHERE id = ?", ticket));
		assertEquals("NEW", row.get("status"));
		assertEquals("MEDIUM", row.get("priority"));
		assertEquals(null, row.get("assignee_membership_id"));
		assertEquals(7, ticket.version());
	}

	@Test
	void statusPriorityAndTextAreValidated() {
		var alpha = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");

		expectViolation(alpha, "ck_tickets_status", """
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, subject, description, status)
				VALUES (?, ?, 'Subject', 'Description', 'REOPENED')""", alpha, customer);
		expectViolation(alpha, "ck_tickets_priority", """
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, subject, description, priority)
				VALUES (?, ?, 'Subject', 'Description', 'URGENT')""", alpha, customer);
		expectViolation(alpha, "ck_tickets_subject", """
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, subject, description)
				VALUES (?, ?, '   ', 'Description')""", alpha, customer);
		expectViolation(alpha, "ck_tickets_description", """
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, subject, description)
				VALUES (?, ?, 'Subject', repeat('x', 20001))""", alpha, customer);

		var ticket = insertTicket(alpha, customer, null);
		expectViolation(alpha, "ck_ticket_comments_visibility", """
				INSERT INTO tickets.ticket_comments (organization_id, ticket_id, author_membership_id, visibility, body)
				VALUES (?, ?, ?, 'PRIVATE', 'Body')""", alpha, ticket, customer);
		expectViolation(alpha, "ck_ticket_comments_body", """
				INSERT INTO tickets.ticket_comments (organization_id, ticket_id, author_membership_id, visibility, body)
				VALUES (?, ?, ?, 'PUBLIC', '')""", alpha, ticket, customer);
	}

	// --- References stay inside one organization -----------------------------------------------

	@Test
	void theRequesterAndTheAssigneeMustBelongToTheTicketsOrganization() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaCustomer = createMembership(alpha, "CUSTOMER");
		var betaCustomer = createMembership(beta, "CUSTOMER");
		var betaAgent = createMembership(beta, "AGENT");

		expectViolation(alpha, "fk_tickets_requester", """
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, subject, description)
				VALUES (?, ?, 'Subject', 'Description')""", alpha, betaCustomer);
		expectViolation(alpha, "fk_tickets_assignee", """
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, assignee_membership_id, subject, description)
				VALUES (?, ?, ?, 'Subject', 'Description')""", alpha, alphaCustomer, betaAgent);

		var ticket = insertTicket(alpha, alphaCustomer, null);
		expectViolation(alpha, "fk_tickets_assignee",
				"UPDATE tickets.tickets SET assignee_membership_id = ? WHERE id = ?", betaAgent, ticket);
	}

	@Test
	void aCommentBelongsToATicketAndAnAuthorOfTheSameOrganization() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaCustomer = createMembership(alpha, "CUSTOMER");
		var betaAgent = createMembership(beta, "AGENT");
		var alphaTicket = insertTicket(alpha, alphaCustomer, null);
		var betaTicket = insertTicket(beta, createMembership(beta, "CUSTOMER"), null);

		expectViolation(alpha, "fk_ticket_comments_ticket", """
				INSERT INTO tickets.ticket_comments (organization_id, ticket_id, author_membership_id, visibility, body)
				VALUES (?, ?, ?, 'PUBLIC', 'Body')""", alpha, betaTicket, alphaCustomer);
		expectViolation(alpha, "fk_ticket_comments_author", """
				INSERT INTO tickets.ticket_comments (organization_id, ticket_id, author_membership_id, visibility, body)
				VALUES (?, ?, ?, 'INTERNAL', 'Body')""", alpha, alphaTicket, betaAgent);
	}

	// --- Row-level security with the application role ------------------------------------------

	@Test
	void ticketsAndCommentsAreVisibleOnlyInTheirOrganizationsContext() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaCustomer = createMembership(alpha, "CUSTOMER");
		var ticket = insertTicket(alpha, alphaCustomer, null);
		insertComment(alpha, ticket, alphaCustomer, "PUBLIC");

		assertEquals(1, countIn(alpha, "tickets.tickets", ticket));
		assertEquals(1, commentsIn(alpha, ticket));
		assertEquals(0, countIn(beta, "tickets.tickets", ticket));
		assertEquals(0, commentsIn(beta, ticket));
		assertEquals(0, countWithoutContext("SELECT count(*) FROM tickets.tickets WHERE id = ?", ticket),
				"without a context no ticket is visible");
		assertEquals(0, countWithoutContext("SELECT count(*) FROM tickets.ticket_comments WHERE ticket_id = ?", ticket),
				"without a context no comment is visible");
	}

	@Test
	void anotherOrganizationsContextCanNeitherWriteNorChangeItsRows() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaCustomer = createMembership(alpha, "CUSTOMER");
		var ticket = insertTicket(alpha, alphaCustomer, null);

		var error = assertThrows(DataAccessException.class, () -> inOrganization(beta, () -> jdbcTemplate.update("""
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, subject, description)
				VALUES (?, ?, 'Subject', 'Description')""", alpha, alphaCustomer)));
		assertTrue(error.getMostSpecificCause().getMessage().contains("row-level security"),
				error.getMostSpecificCause().getMessage());
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"UPDATE tickets.tickets SET status = 'CLOSED' WHERE id = ?", ticket)));
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"DELETE FROM tickets.tickets WHERE id = ?", ticket)));
		assertEquals("NEW", inOrganization(alpha, () -> jdbcTemplate.queryForObject(
				"SELECT status FROM tickets.tickets WHERE id = ?", String.class, ticket)));
	}

	@Test
	void theContextDoesNotOutliveItsTransaction() {
		var alpha = createOrganization();
		var ticket = insertTicket(alpha, createMembership(alpha, "CUSTOMER"), null);

		assertEquals(1, countIn(alpha, "tickets.tickets", ticket));
		assertEquals(0, countWithoutContext("SELECT count(*) FROM tickets.tickets WHERE id = ?", ticket));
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

	private UUID insertTicket(UUID organizationId, UUID requester, UUID assignee) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, assignee_membership_id, subject, description)
				VALUES (?, ?, ?, 'Cannot sign in', 'The page keeps loading.') RETURNING id""", UUID.class,
				organizationId, requester, assignee));
	}

	private void insertComment(UUID organizationId, UUID ticketId, UUID author, String visibility) {
		inOrganization(organizationId, () -> jdbcTemplate.update("""
				INSERT INTO tickets.ticket_comments (organization_id, ticket_id, author_membership_id, visibility, body)
				VALUES (?, ?, ?, ?, 'Thanks, we are looking into it.')""", organizationId, ticketId, author, visibility));
	}

	private int countIn(UUID organizationId, String table, UUID id) {
		return inOrganization(organizationId,
				() -> jdbcTemplate.queryForObject("SELECT count(*) FROM " + table + " WHERE id = ?", Integer.class, id));
	}

	private int countWithoutContext(String sql, UUID id) {
		Integer count = transactionTemplate.execute(transaction -> jdbcTemplate.queryForObject(sql, Integer.class, id));
		return count == null ? -1 : count;
	}

	private int commentsIn(UUID organizationId, UUID ticketId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM tickets.ticket_comments WHERE ticket_id = ?", Integer.class, ticketId));
	}

	private void expectViolation(UUID organizationId, String constraint, String sql, Object... arguments) {
		var error = assertThrows(DataAccessException.class,
				() -> inOrganization(organizationId, () -> jdbcTemplate.update(sql, arguments)));
		var message = error.getMostSpecificCause().getMessage();
		assertTrue(message.contains(constraint), "expected " + constraint + " but got: " + message);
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
