package com.vernudesk.assistant.internal;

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
 * Schema of {@code V11__assistant_conversations.sql} (VD-S5-13, ADR-0015), exercised with the
 * application role from an empty database: what a conversation and a turn must carry, composite
 * foreign keys that keep both inside one organization, the cascade of a conversation to its turns,
 * and row-level security by organization.
 */
@SpringBootTest
class ConversationSchemaIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	// --- Constraints -----------------------------------------------------------------------------

	@Test
	void aConversationHasAnAudienceATitleAndBoundedTurns() {
		var alpha = createOrganization();
		var member = createMembership(alpha);

		var conversation = insertConversation(alpha, member);
		var row = inOrganization(alpha, () -> jdbcTemplate.queryForMap(
				"SELECT turn_count, created_at = last_message_at AS same FROM assistant.conversations WHERE id = ?",
				conversation));
		assertEquals(0, row.get("turn_count"));
		assertEquals(true, row.get("same"));

		expectViolation(alpha, "ck_conversations_audience", conversationSql("'ADMIN'", "'Title'"), alpha, member);
		expectViolation(alpha, "ck_conversations_title", conversationSql("'STAFF'", "'  '"), alpha, member);
		expectViolation(alpha, "ck_conversations_turn_count",
				"UPDATE assistant.conversations SET turn_count = 101 WHERE id = ?", conversation);
		expectViolation(alpha, "ck_conversations_dates",
				"UPDATE assistant.conversations SET last_message_at = created_at - interval '1 second' WHERE id = ?",
				conversation);
		assertThrows(DataAccessException.class, () -> inOrganization(alpha,
				() -> jdbcTemplate.update(conversationSql("'STAFF'", "repeat('x', 81)"), alpha, member)));
	}

	@Test
	void aTurnHasAQuestionAnOutcomeAndSourcesOnlyWithAnAnswer() {
		var alpha = createOrganization();
		var conversation = insertConversation(alpha, createMembership(alpha));

		insertTurn(alpha, conversation, 1, "'Q?'", "'A [1]'", "'ANSWERED'", "'[{\"number\": 1}]'");
		insertTurn(alpha, conversation, 2, "'Hi'", "NULL", "'NO_EVIDENCE'", "'[]'");
		expectViolation(alpha, "uq_conversation_turns_position",
				turnSql(1, "'Q?'", "'A'", "'CONVERSATION'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_position",
				turnSql(101, "'Q?'", "'A'", "'CONVERSATION'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_question",
				turnSql(3, "' '", "'A'", "'CONVERSATION'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_question",
				turnSql(3, "repeat('q', 1001)", "'A'", "'CONVERSATION'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_outcome",
				turnSql(3, "'Q?'", "'A'", "'ERROR'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_answer",
				turnSql(3, "'Q?'", "NULL", "'ANSWERED'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_answer",
				turnSql(3, "'Q?'", "'A'", "'NO_EVIDENCE'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_answer",
				turnSql(3, "'Q?'", "repeat('a', 20001)", "'ANSWERED'", "'[]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_sources",
				turnSql(3, "'Q?'", "'Hello'", "'CONVERSATION'", "'[{\"number\": 1}]'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_sources",
				turnSql(3, "'Q?'", "'A'", "'ANSWERED'", "'{}'"), alpha, conversation);
		expectViolation(alpha, "ck_conversation_turns_language", """
				INSERT INTO assistant.conversation_turns
				    (organization_id, conversation_id, position, question, answer, outcome, language)
				VALUES (?, ?, 3, 'Q?', 'A', 'CONVERSATION', 'fr')""", alpha, conversation);
	}

	@Test
	void aConversationBelongsToAMembershipOfItsOrganizationAndTakesItsTurnsWithIt() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var betaMember = createMembership(beta);
		var conversation = insertConversation(alpha, createMembership(alpha));
		insertTurn(alpha, conversation, 1, "'Q?'", "'A'", "'CONVERSATION'", "'[]'");

		expectViolation(alpha, "fk_conversations_membership", conversationSql("'STAFF'", "'Title'"), alpha,
				betaMember);
		var betaConversation = insertConversation(beta, betaMember);
		expectViolation(alpha, "fk_conversation_turns_conversation",
				turnSql(2, "'Q?'", "'A'", "'CONVERSATION'", "'[]'"), alpha, betaConversation);

		assertEquals(1, inOrganization(alpha,
				() -> jdbcTemplate.update("DELETE FROM assistant.conversations WHERE id = ?", conversation)));
		assertEquals(0, inOrganization(alpha, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM assistant.conversation_turns WHERE conversation_id = ?", Integer.class,
				conversation)), "the turns go with their conversation");
	}

	// --- Row-level security with the application role ------------------------------------------

	@Test
	void conversationsAndTurnsAreVisibleOnlyInTheirOrganizationsContext() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var conversation = insertConversation(alpha, createMembership(alpha));
		insertTurn(alpha, conversation, 1, "'Q?'", "'A'", "'CONVERSATION'", "'[]'");

		assertEquals(1, count(alpha, "assistant.conversations", "id", conversation));
		assertEquals(1, count(alpha, "assistant.conversation_turns", "conversation_id", conversation));
		assertEquals(0, count(beta, "assistant.conversations", "id", conversation));
		assertEquals(0, count(beta, "assistant.conversation_turns", "conversation_id", conversation));
		assertEquals(0, countWithoutContext("assistant.conversations", "id", conversation),
				"without a context no conversation is visible");
		assertEquals(0, countWithoutContext("assistant.conversation_turns", "conversation_id", conversation),
				"without a context no turn is visible");
	}

	@Test
	void anotherOrganizationsContextCanNeitherWriteNorChangeItsRows() {
		var alpha = createOrganization();
		var beta = createOrganization();
		var member = createMembership(alpha);
		var conversation = insertConversation(alpha, member);
		insertTurn(alpha, conversation, 1, "'Q?'", "'A'", "'CONVERSATION'", "'[]'");

		expectRowSecurityViolation(beta, conversationSql("'STAFF'", "'Title'"), alpha, member);
		expectRowSecurityViolation(beta, turnSql(2, "'Q?'", "'A'", "'CONVERSATION'", "'[]'"), alpha, conversation);
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"UPDATE assistant.conversations SET audience = 'CUSTOMER' WHERE id = ?", conversation)));
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"UPDATE assistant.conversation_turns SET answer = 'Injected' WHERE conversation_id = ?",
				conversation)));
		assertEquals(0, inOrganization(beta, () -> jdbcTemplate.update(
				"DELETE FROM assistant.conversations WHERE id = ?", conversation)));

		assertEquals("A", inOrganization(alpha, () -> jdbcTemplate.queryForObject(
				"SELECT answer FROM assistant.conversation_turns WHERE conversation_id = ?", String.class,
				conversation)));
		var error = assertThrows(DataAccessException.class, () -> inOrganization(alpha, () -> jdbcTemplate
			.update("UPDATE assistant.conversations SET organization_id = ? WHERE id = ?", beta, conversation)));
		var message = error.getMostSpecificCause().getMessage();
		assertTrue(message.contains("row-level security") || message.contains("fk_"), message);
	}

	@Test
	void theContextDoesNotOutliveItsTransaction() {
		var alpha = createOrganization();
		var conversation = insertConversation(alpha, createMembership(alpha));

		assertEquals(1, count(alpha, "assistant.conversations", "id", conversation));
		assertEquals(0, countWithoutContext("assistant.conversations", "id", conversation));
	}

	// --- Helpers -------------------------------------------------------------------------------

	private static String conversationSql(String audience, String title) {
		return """
				INSERT INTO assistant.conversations (organization_id, membership_id, audience, title)
				VALUES (?, ?, %s, %s)""".formatted(audience, title);
	}

	private static String turnSql(int position, String question, String answer, String outcome, String sources) {
		return """
				INSERT INTO assistant.conversation_turns
				    (organization_id, conversation_id, position, question, answer, outcome, language, sources)
				VALUES (?, ?, %d, %s, %s, %s, 'en', %s::jsonb)""".formatted(position, question, answer, outcome,
				sources);
	}

	private UUID insertConversation(UUID organizationId, UUID membershipId) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				conversationSql("'STAFF'", "'Title'") + " RETURNING id", UUID.class, organizationId, membershipId));
	}

	private void insertTurn(UUID organizationId, UUID conversationId, int position, String question, String answer,
			String outcome, String sources) {
		inOrganization(organizationId, () -> jdbcTemplate.update(turnSql(position, question, answer, outcome, sources),
				organizationId, conversationId));
	}

	private int count(UUID organizationId, String table, String column, UUID id) {
		return inOrganization(organizationId, () -> jdbcTemplate
			.queryForObject("SELECT count(*) FROM %s WHERE %s = ?".formatted(table, column), Integer.class, id));
	}

	private int countWithoutContext(String table, String column, UUID id) {
		return transactionTemplate.execute(transaction -> jdbcTemplate
			.queryForObject("SELECT count(*) FROM %s WHERE %s = ?".formatted(table, column), Integer.class, id));
	}

	private void expectViolation(UUID organizationId, String constraint, String sql, Object... arguments) {
		var error = assertThrows(DataAccessException.class,
				() -> inOrganization(organizationId, () -> jdbcTemplate.update(sql, arguments)));
		var message = error.getMostSpecificCause().getMessage();
		assertTrue(message.contains(constraint), message);
	}

	private void expectRowSecurityViolation(UUID organizationId, String sql, Object... arguments) {
		var error = assertThrows(DataAccessException.class,
				() -> inOrganization(organizationId, () -> jdbcTemplate.update(sql, arguments)));
		var message = error.getMostSpecificCause().getMessage();
		assertTrue(message.contains("row-level security"), message);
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

	private UUID createMembership(UUID organizationId) {
		var userId = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				"member-" + UUID.randomUUID() + "@example.com", "Member");
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, 'AGENT') RETURNING id""", UUID.class, organizationId, userId));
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
