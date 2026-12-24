package com.vernudesk.assistant.internal;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The saved conversations of the assistant (VD-S5-13, ADR-0015), through the HTTP API, with real
 * rows under RLS and fake models: who can list, open, continue and delete them, what an author who
 * became a customer still sees, sources resolved again with the reader's permissions, the limits,
 * the retention and the logs. The tests ADR-0015 requires.
 */
@SpringBootTest(properties = { "vernudesk.assistant.limits.per-member-per-day=100000",
		"vernudesk.assistant.limits.per-organization-per-day=100000",
		"vernudesk.assistant.limits.global-per-minute=100000", "vernudesk.assistant.limits.global-per-day=100000" })
@AutoConfigureMockMvc
@Import(AssistantAnswersIntegrationTests.FakeModels.class)
@ExtendWith(OutputCaptureExtension.class)
class ConversationsIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String ASSISTANT = "/api/organizations/{organizationId}/assistant";
	private static final String CONVERSATIONS = ASSISTANT + "/conversations";
	private static final String CONVERSATION = CONVERSATIONS + "/{conversationId}";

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
	private AssistantAnswersIntegrationTests.RecordingChatModel chat;

	@Autowired
	private Conversations conversations;

	@BeforeEach
	void resetTheChatModel() {
		chat.prompts.clear();
		chat.answer = prompt -> AssistantAnswersIntegrationTests.reply("CHAT: Hello!");
	}

	@Test
	void aQuestionStartsAConversationThatTheAuthorListsOpensAndContinues() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var text = "Refunds go back to the card within five days.";
		var refunds = article(alpha, admin, "Refunds", text, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		var question = "  How long do refunds take,\n when the order was paid by card and then cancelled by the customer?";

		chat.answer = prompt -> AssistantAnswersIntegrationTests.reply("NO_EVIDENCE");
		var id = conversationOf(ask(alpha, admin, question, null).andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("NO_EVIDENCE")));
		chat.answer = prompt -> AssistantAnswersIntegrationTests.reply("Five days [1].");
		ask(alpha, admin, text, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("ANSWERED"))
			.andExpect(jsonPath("$.conversationId").value(id.toString()))
			.andExpect(jsonPath("$.sources[0].available").value(true));

		var title = "How long do refunds take, when the order was paid by card and then cancelled by…";
		assertEquals(80, title.codePointCount(0, title.length()));
		perform(get(CONVERSATIONS, alpha), admin).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(id.toString()))
			.andExpect(jsonPath("$[0].title").value(title))
			.andExpect(jsonPath("$[0].turnCount").value(2))
			.andExpect(jsonPath("$[0].createdAt").isNotEmpty())
			.andExpect(jsonPath("$[0].lastMessageAt").isNotEmpty());
		perform(get(CONVERSATION, alpha, id), admin).andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value(title))
			.andExpect(jsonPath("$.turns.length()").value(2))
			.andExpect(jsonPath("$.turns[0].position").value(1))
			.andExpect(jsonPath("$.turns[0].question").value(question.strip()))
			.andExpect(jsonPath("$.turns[0].outcome").value("NO_EVIDENCE"))
			.andExpect(jsonPath("$.turns[0].answer").doesNotExist())
			.andExpect(jsonPath("$.turns[0].sources.length()").value(0))
			.andExpect(jsonPath("$.turns[1].outcome").value("ANSWERED"))
			.andExpect(jsonPath("$.turns[1].answer").value("Five days [1]."))
			.andExpect(jsonPath("$.turns[1].sources[0].number").value(1))
			.andExpect(jsonPath("$.turns[1].sources[0].available").value(true))
			.andExpect(jsonPath("$.turns[1].sources[0].documentId").value(refunds.toString()))
			.andExpect(jsonPath("$.turns[1].sources[0].documentTitle").value("Refunds"))
			.andExpect(jsonPath("$.turns[1].sources[0].excerpt").value(text));

		// Only references are stored, never the passage or its title.
		var stored = inOrganization(alpha, () -> jdbcTemplate.queryForObject(
				"SELECT sources::text FROM assistant.conversation_turns WHERE conversation_id = ? AND position = 2",
				String.class, id));
		assertFalse(stored.contains("Refunds") || stored.contains("five days"), stored);
		assertTrue(stored.contains(refunds.toString()), stored);
	}

	@Test
	void nobodyElseListsOpensContinuesOrDeletesAConversation() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var author = createMember(alpha, "AGENT");
		var colleague = createMember(alpha, "OWNER");
		var outsider = createMember(beta, "ADMIN");
		var id = conversationOf(ask(alpha, author, "Hello", null).andExpect(status().isOk()));

		perform(get(CONVERSATIONS, alpha), colleague).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		perform(get(CONVERSATION, alpha, id), colleague).andExpect(status().isNotFound());
		ask(alpha, colleague, "Hello again", id).andExpect(status().isNotFound());
		perform(delete(CONVERSATION, alpha, id), colleague).andExpect(status().isNotFound());
		perform(delete(CONVERSATIONS, alpha), colleague).andExpect(status().isNoContent());

		// Not through another organization either, where the path is checked first.
		perform(get(CONVERSATION, beta, id), outsider).andExpect(status().isNotFound());
		perform(get(CONVERSATION, alpha, id), outsider).andExpect(status().isNotFound());
		perform(get(CONVERSATIONS, alpha), outsider).andExpect(status().isNotFound());

		// The same account, a member of beta too, sees there nothing of what it wrote in alpha.
		var authorInBeta = addMembership(beta, author, "AGENT");
		perform(get(CONVERSATIONS, beta), authorInBeta).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		perform(get(CONVERSATION, beta, id), authorInBeta).andExpect(status().isNotFound());
		ask(beta, authorInBeta, "Hello", id).andExpect(status().isNotFound());

		// A platform operator gets nothing.
		var operator = createMember(beta, "CUSTOMER");
		assignPlatformOperator(operator.userId());
		perform(get(CONVERSATIONS, alpha), operator).andExpect(status().isNotFound());
		perform(get(CONVERSATION, alpha, id), operator).andExpect(status().isNotFound());

		assertEquals(1, chat.prompts.size(), "only the author's question reached the model");
		perform(get(CONVERSATION, alpha, id), author).andExpect(status().isOk())
			.andExpect(jsonPath("$.turns.length()").value(1));
	}

	@Test
	void anAuthorWhoBecomesACustomerNoLongerSeesTheStaffConversations() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var staff = conversationOf(ask(alpha, agent, "As staff", null).andExpect(status().isOk()));
		setRole(alpha, agent, "CUSTOMER");
		var customer = conversationOf(ask(alpha, agent, "As a customer", null).andExpect(status().isOk()));

		perform(get(CONVERSATIONS, alpha), agent).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(customer.toString()));
		perform(get(CONVERSATION, alpha, staff), agent).andExpect(status().isNotFound());
		ask(alpha, agent, "Continue", staff).andExpect(status().isNotFound());
		perform(delete(CONVERSATION, alpha, staff), agent).andExpect(status().isNotFound());

		// Back to the staff, both are there; deleting all also takes the hidden ones.
		setRole(alpha, agent, "AGENT");
		perform(get(CONVERSATIONS, alpha), agent).andExpect(jsonPath("$.length()").value(2));
		setRole(alpha, agent, "CUSTOMER");
		perform(delete(CONVERSATIONS, alpha), agent).andExpect(status().isNoContent());
		assertEquals(0, conversationsOf(alpha, agent));
	}

	@Test
	void aSourceThatChangedOrIsNoLongerVisibleComesBackUnavailable() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var customer = createMember(alpha, "CUSTOMER");
		var texts = List.of("Shipping takes two days.", "Returns are free.", "Gift cards never expire.",
				"Invoices are monthly.");
		var documents = texts.stream()
			.map(text -> article(alpha, admin, "Doc " + text, text, "SHARED_WITH_CUSTOMERS", "PUBLISHED"))
			.toList();
		chat.answer = prompt -> AssistantAnswersIntegrationTests.reply("Yes [1].");
		var ids = texts.stream().map(text -> {
			try {
				return conversationOf(ask(alpha, customer, text, null).andExpect(status().isOk())
					.andExpect(jsonPath("$.outcome").value("ANSWERED")));
			}
			catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();

		inOrganization(alpha, () -> {
			jdbcTemplate.update("UPDATE knowledge.knowledge_documents SET visibility = 'INTERNAL' WHERE id = ?",
					documents.get(0));
			jdbcTemplate.update("UPDATE knowledge.knowledge_documents SET publication_status = 'DRAFT' WHERE id = ?",
					documents.get(1));
			// A change of text replaces the chunks (VD-048).
			return jdbcTemplate.update("DELETE FROM knowledge.knowledge_chunks WHERE document_id = ?",
					documents.get(2));
		});

		for (int i = 0; i < 3; i++) {
			perform(get(CONVERSATION, alpha, ids.get(i)), customer).andExpect(status().isOk())
				.andExpect(jsonPath("$.turns[0].answer").value("Yes [1]."))
				.andExpect(jsonPath("$.turns[0].sources[0].number").value(1))
				.andExpect(jsonPath("$.turns[0].sources[0].available").value(false))
				.andExpect(jsonPath("$.turns[0].sources[0].documentId").doesNotExist())
				.andExpect(jsonPath("$.turns[0].sources[0].documentTitle").doesNotExist())
				.andExpect(jsonPath("$.turns[0].sources[0].excerpt").doesNotExist());
		}
		perform(get(CONVERSATION, alpha, ids.get(3)), customer)
			.andExpect(jsonPath("$.turns[0].sources[0].available").value(true))
			.andExpect(jsonPath("$.turns[0].sources[0].excerpt").value(texts.get(3)));
	}

	@Test
	void theFiftyFirstConversationDeletesTheOldestAndTheHundredAndFirstTurnIs409() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var oldest = conversation(alpha, agent, "STAFF", 1, 20);
		for (int i = 0; i < 49; i++) {
			conversation(alpha, agent, "STAFF", 1, 10);
		}
		assertEquals(50, conversationsOf(alpha, agent));

		ask(alpha, agent, "One more", null).andExpect(status().isOk());
		assertEquals(50, conversationsOf(alpha, agent));
		perform(get(CONVERSATION, alpha, oldest), agent).andExpect(status().isNotFound());

		var full = conversation(alpha, agent, "STAFF", Conversations.MAX_TURNS, 0);
		chat.prompts.clear();
		ask(alpha, agent, "And one more?", full).andExpect(status().isConflict())
			.andExpect(jsonPath("$.maxTurns").value(100));
		assertEquals(0, chat.prompts.size(), "a full conversation spends no quota");
	}

	@Test
	void expiredConversationsAreHiddenAndPurgedOnlyInTheirOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var colleague = createMember(alpha, "AGENT");
		var betaAgent = createMember(beta, "AGENT");
		var fresh = conversation(alpha, agent, "STAFF", 1, 29);
		conversation(alpha, colleague, "STAFF", 1, 31);
		var betaExpired = conversation(beta, betaAgent, "STAFF", 1, 31);

		conversations.forgetPurges();
		perform(get(CONVERSATIONS, alpha), agent).andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(fresh.toString()));
		assertEquals(0, conversationsOf(alpha, colleague), "an expired conversation of anyone in alpha is purged");
		assertEquals(1, conversationsOf(beta, betaAgent), "another organization is not touched");

		// Until the next purge, a conversation that expires is not shown, opened, continued or deleted.
		var expired = conversation(alpha, agent, "STAFF", 1, 31);
		perform(get(CONVERSATIONS, alpha), agent).andExpect(jsonPath("$.length()").value(1));
		perform(get(CONVERSATION, alpha, expired), agent).andExpect(status().isNotFound());
		ask(alpha, agent, "Continue", expired).andExpect(status().isNotFound());
		perform(delete(CONVERSATION, alpha, expired), agent).andExpect(status().isNotFound());
		assertEquals(2, conversationsOf(alpha, agent), "still there until the next purge");
		assertEquals(0, conversationsOf(alpha, colleague));
		perform(get(CONVERSATION, beta, betaExpired), betaAgent).andExpect(status().isNotFound());
	}

	@Test
	void deletingRemovesOneOrAllOfTheMembersConversations() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var colleague = createMember(alpha, "AGENT");
		var first = conversationOf(ask(alpha, agent, "First", null));
		conversationOf(ask(alpha, agent, "Second", null));
		var others = conversationOf(ask(alpha, colleague, "Theirs", null));

		perform(delete(CONVERSATION, alpha, first), agent).andExpect(status().isNoContent());
		perform(get(CONVERSATION, alpha, first), agent).andExpect(status().isNotFound());
		perform(delete(CONVERSATION, alpha, first), agent).andExpect(status().isNotFound());
		assertEquals(1, conversationsOf(alpha, agent));
		assertEquals(0, inOrganization(alpha, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM assistant.conversation_turns WHERE conversation_id = ?", Integer.class, first)));

		perform(delete(CONVERSATIONS, alpha), agent).andExpect(status().isNoContent());
		assertEquals(0, conversationsOf(alpha, agent));
		perform(get(CONVERSATION, alpha, others), colleague).andExpect(status().isOk());
		perform(delete(CONVERSATION, alpha, UUID.randomUUID()), agent).andExpect(status().isNotFound());
	}

	@Test
	void theLogsKeepNoQuestionAnswerTitleOrConversation(CapturedOutput output) throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		chat.answer = prompt -> AssistantAnswersIntegrationTests.reply("CHAT: Secret reply zebra.");
		var id = conversationOf(ask(alpha, agent, "Secret question kangaroo", null).andExpect(status().isOk()));
		ask(alpha, agent, "Secret follow-up platypus", id).andExpect(status().isOk());
		perform(get(CONVERSATIONS, alpha), agent).andExpect(status().isOk());
		perform(get(CONVERSATION, alpha, id), agent).andExpect(status().isOk());
		perform(delete(CONVERSATION, alpha, id), agent).andExpect(status().isNoContent());

		var logs = output.getOut() + output.getErr();
		assertTrue(logs.contains("Assistant question:"), "the questions were logged");
		for (var secret : List.of("kangaroo", "zebra", "platypus", id.toString())) {
			assertFalse(logs.contains(secret), secret);
		}
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID userId, UUID membershipId, MockHttpSession session) {
	}

	private ResultActions ask(UUID organizationId, Member member, String question, UUID conversationId)
			throws Exception {
		var conversation = conversationId == null ? "" : ", \"conversationId\": \"" + conversationId + "\"";
		return perform(post(ASSISTANT + "/questions", organizationId).contentType(MediaType.APPLICATION_JSON)
			.content("{\"question\": \"" + question.replace("\n", "\\n") + "\"" + conversation + "}"), member);
	}

	private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request, Member member) throws Exception {
		return mockMvc.perform(request.session(member.session()).with(csrf()));
	}

	private static UUID conversationOf(ResultActions result) throws Exception {
		return UUID.fromString(
				JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.conversationId"));
	}

	private int conversationsOf(UUID organizationId, Member member) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM assistant.conversations WHERE membership_id = ?", Integer.class,
				member.membershipId()));
	}

	/**
	 * A conversation of the member with {@code turns} turns, its last message {@code daysAgo} days
	 * ago; written directly, as {@link ConversationStore} would.
	 */
	private UUID conversation(UUID organizationId, Member member, String audience, int turns, int daysAgo) {
		return inOrganization(organizationId, () -> {
			var id = jdbcTemplate.queryForObject("""
					INSERT INTO assistant.conversations
					    (organization_id, membership_id, audience, title, turn_count, created_at, last_message_at)
					VALUES (?, ?, ?, 'Old', ?, now() - make_interval(days => ?), now() - make_interval(days => ?))
					RETURNING id""", UUID.class, organizationId, member.membershipId(), audience, turns, daysAgo,
					daysAgo);
			for (int position = 1; position <= turns; position++) {
				jdbcTemplate.update("""
						INSERT INTO assistant.conversation_turns
						    (organization_id, conversation_id, position, question, answer, outcome, language)
						VALUES (?, ?, ?, 'Q?', 'A', 'CONVERSATION', 'en')""", organizationId, id, position);
			}
			return id;
		});
	}

	private void setRole(UUID organizationId, Member member, String role) {
		inOrganization(organizationId, () -> jdbcTemplate.update(
				"UPDATE organizations.organization_memberships SET role = ? WHERE id = ?", role, member.membershipId()));
	}

	/** Platform roles can only be granted by the owner role until P-5 is resolved (ADR-0006). */
	private static void assignPlatformOperator(UUID userId) throws SQLException {
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.executeUpdate("""
					INSERT INTO organizations.platform_user_roles (user_id, role_id)
					SELECT '%s', id FROM organizations.roles WHERE scope = 'PLATFORM' AND code = 'PLATFORM_OPERATOR'"""
				.formatted(userId));
		}
	}

	private UUID article(UUID organizationId, Member creator, String title, String body, String visibility,
			String publication) {
		return inOrganization(organizationId, () -> {
			var documentId = jdbcTemplate.queryForObject("""
					INSERT INTO knowledge.knowledge_documents (organization_id, document_type, title, body, visibility,
					    publication_status, indexing_status, indexed_at, created_by_membership_id)
					VALUES (?, 'ARTICLE', ?, ?, ?, ?, 'INDEXED', now(), ?) RETURNING id""", UUID.class, organizationId,
					title, body, visibility, publication, creator.membershipId());
			var chunkId = jdbcTemplate.queryForObject("""
					INSERT INTO knowledge.knowledge_chunks (organization_id, document_id, chunk_index, content)
					VALUES (?, ?, 0, ?) RETURNING id""", UUID.class, organizationId, documentId, body);
			jdbcTemplate.update("""
					INSERT INTO knowledge.knowledge_chunk_embeddings (chunk_id, organization_id, model, embedding)
					VALUES (?, ?, 'gemini-embedding-001', ?::vector)""", chunkId, organizationId,
					Arrays.toString(AssistantAnswersIntegrationTests.FakeModels.vectorOf(body)));
			return documentId;
		});
	}

	private UUID createOrganization() {
		return transactionTemplate.execute(transaction -> {
			var id = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
			bind(id);
			jdbcTemplate.update(
					"INSERT INTO organizations.organizations (id, slug, name, status) VALUES (?, ?, ?, 'ACTIVE')", id,
					"org-" + UUID.randomUUID(), "Organization");
			return id;
		});
	}

	private Member createMember(UUID organizationId, String role) throws Exception {
		var email = "member-" + UUID.randomUUID() + "@example.com";
		var userId = jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				email, "Member");
		jdbcTemplate.update("INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, ?)",
				userId, passwordEncoder.encode(PASSWORD));
		var membershipId = insertMembership(organizationId, userId, role);
		var login = mockMvc.perform(post("/api/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return new Member(userId, membershipId, (MockHttpSession) login.getRequest().getSession(false));
	}

	/** The same account, signed in with the same session, as a member of another organization too. */
	private Member addMembership(UUID organizationId, Member member, String role) {
		return new Member(member.userId(), insertMembership(organizationId, member.userId(), role), member.session());
	}

	private UUID insertMembership(UUID organizationId, UUID userId, String role) {
		return inOrganization(organizationId, () -> jdbcTemplate.queryForObject("""
				INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
				VALUES (?, ?, ?) RETURNING id""", UUID.class, organizationId, userId, role));
	}

	private <T> T inOrganization(UUID organizationId, java.util.function.Supplier<T> work) {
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
