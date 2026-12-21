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
 * Schema of {@code V7__ticket_attachments.sql} (VD-S2-05, ADR-0009) with the application role:
 * constraints, references kept inside one organization and one ticket, and row-level security.
 */
@SpringBootTest
class TicketAttachmentSchemaIntegrationTests {

	private static final String INSERT = """
			INSERT INTO tickets.ticket_attachments (organization_id, ticket_id, comment_id, uploader_membership_id,
			    storage_key, original_filename, content_type, size_bytes, sha256)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Test
	void aValidAttachmentGetsAVersion7Id() {
		var alpha = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");
		var ticket = insertTicket(alpha, customer);
		var comment = insertComment(alpha, ticket, customer);

		var ofTicket = insert(alpha, ticket, null, customer, key(alpha), "report.pdf", "application/pdf", 10);
		var ofComment = insert(alpha, ticket, comment, customer, key(alpha), "shot.png", "image/png", 10);

		assertEquals(7, ofTicket.version());
		assertEquals(7, ofComment.version());
	}

	@Test
	void columnsAreValidated() {
		var alpha = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");
		var ticket = insertTicket(alpha, customer);

		expectViolation(alpha, "ck_ticket_attachments_content_type",
				() -> insert(alpha, ticket, null, customer, key(alpha), "page.html", "text/html", 10));
		expectViolation(alpha, "ck_ticket_attachments_size",
				() -> insert(alpha, ticket, null, customer, key(alpha), "big.pdf", "application/pdf", 10_485_761));
		expectViolation(alpha, "ck_ticket_attachments_size",
				() -> insert(alpha, ticket, null, customer, key(alpha), "empty.pdf", "application/pdf", 0));
		expectViolation(alpha, "ck_ticket_attachments_filename",
				() -> insert(alpha, ticket, null, customer, key(alpha), "  ", "application/pdf", 10));
		expectViolation(alpha, "ck_ticket_attachments_sha256", () -> inOrganization(alpha,
				() -> jdbcTemplate.queryForObject(INSERT, UUID.class, alpha, ticket, null, customer, key(alpha),
						"a.pdf", "application/pdf", 10, new byte[16])));
		var duplicated = key(alpha);
		insert(alpha, ticket, null, customer, duplicated, "a.pdf", "application/pdf", 10);
		expectViolation(alpha, "uq_ticket_attachments_storage_key",
				() -> insert(alpha, ticket, null, customer, duplicated, "b.pdf", "application/pdf", 10));
	}

	@Test
	void theStorageKeyMustLiveUnderTheOrganizationsPrefix() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");
		var ticket = insertTicket(alpha, customer);

		for (var key : new String[] { key(beta), alpha + "/../" + UUID.randomUUID(), alpha + "/" + UUID.randomUUID(),
				alpha + "/name.pdf" }) {
			expectViolation(alpha, "ck_ticket_attachments_storage_key",
					() -> insert(alpha, ticket, null, customer, key, "a.pdf", "application/pdf", 10));
		}
	}

	@Test
	void referencesStayInsideTheOrganizationAndTheTicket() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");
		var ticket = insertTicket(alpha, customer);
		var otherTicket = insertTicket(alpha, customer);
		var commentOfOtherTicket = insertComment(alpha, otherTicket, customer);
		var betaCustomer = createMembership(beta, "CUSTOMER");
		var betaTicket = insertTicket(beta, betaCustomer);

		expectViolation(alpha, "fk_ticket_attachments_comment",
				() -> insert(alpha, ticket, commentOfOtherTicket, customer, key(alpha), "a.pdf", "application/pdf", 10));
		expectViolation(alpha, "fk_ticket_attachments_uploader",
				() -> insert(alpha, ticket, null, betaCustomer, key(alpha), "a.pdf", "application/pdf", 10));
		expectViolation(alpha, "fk_ticket_attachments_ticket",
				() -> insert(alpha, betaTicket, null, customer, key(alpha), "a.pdf", "application/pdf", 10));
	}

	@Test
	void attachmentsAreVisibleOnlyInTheirOrganizationsContext() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var customer = createMembership(alpha, "CUSTOMER");
		var ticket = insertTicket(alpha, customer);
		var attachment = insert(alpha, ticket, null, customer, key(alpha), "a.pdf", "application/pdf", 10);

		assertEquals(1, countIn(alpha, attachment));
		assertEquals(0, countIn(beta, attachment));
		assertEquals(0, jdbcTemplate.queryForObject(
				"SELECT count(*) FROM tickets.ticket_attachments WHERE id = ?", Integer.class, attachment));
		// An Alpha row written while Beta's context is bound.
		var error = assertThrows(DataAccessException.class, () -> inOrganization(beta,
				() -> jdbcTemplate.queryForObject(INSERT, UUID.class, alpha, ticket, null, customer, key(alpha), "a.pdf",
						"application/pdf", 10, new byte[32])));
		assertTrue(error.getMostSpecificCause().getMessage().contains("row-level security"),
				error.getMostSpecificCause().getMessage());
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"DELETE FROM tickets.ticket_attachments WHERE id = ?", attachment)));
		assertEquals(1, countIn(alpha, attachment));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private UUID insert(UUID organizationId, UUID ticketId, UUID commentId, UUID uploader, String key,
			String filename, String contentType, long size) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(INSERT, UUID.class, organizationId,
				ticketId, commentId, uploader, key, filename, contentType, size, new byte[32]));
	}

	private String key(UUID organizationId) {
		return organizationId + "/" + jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
	}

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

	private UUID insertTicket(UUID organizationId, UUID requester) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO tickets.tickets (organization_id, requester_membership_id, subject, description)
				VALUES (?, ?, 'Subject', 'Description') RETURNING id""", UUID.class, organizationId, requester));
	}

	private UUID insertComment(UUID organizationId, UUID ticketId, UUID author) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO tickets.ticket_comments (organization_id, ticket_id, author_membership_id, visibility, body)
				VALUES (?, ?, ?, 'PUBLIC', 'Body') RETURNING id""", UUID.class, organizationId, ticketId, author));
	}

	private int countIn(UUID organizationId, UUID id) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM tickets.ticket_attachments WHERE id = ?", Integer.class, id));
	}

	private void expectViolation(UUID organizationId, String constraint, Supplier<?> work) {
		var error = assertThrows(DataAccessException.class, work::get);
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
