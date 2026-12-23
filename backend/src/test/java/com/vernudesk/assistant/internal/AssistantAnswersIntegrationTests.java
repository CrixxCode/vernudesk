package com.vernudesk.assistant.internal;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.google.genai.errors.ServerException;
import com.jayway.jsonpath.JsonPath;
import com.vernudesk.TestDatabase;

import io.micrometer.core.instrument.MeterRegistry;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Answers with the knowledge each member may read (VD-S4-04, VD-S4-05), through the HTTP API.
 * Members, documents, chunks and vectors are real rows in PostgreSQL, under RLS; the embedding
 * model is deterministic (a question equal to a chunk's text finds it at distance zero) and the
 * chat model is a fake that records what it receives, so nothing calls Google.
 *
 * <p>What is checked is what reaches the model and what comes back: a customer's prompt and
 * sources only hold documents shared with customers of their organization, the staff's also hold
 * internal ones, and nobody's hold another organization's. The prompt carries no ids, emails or
 * roles, and the log line no content.
 */
@SpringBootTest(properties = { "vernudesk.assistant.limits.per-member-per-day=3",
		"vernudesk.assistant.limits.per-organization-per-day=100000",
		"vernudesk.assistant.limits.global-per-minute=100000", "vernudesk.assistant.limits.global-per-day=100000" })
@AutoConfigureMockMvc
@Import(AssistantAnswersIntegrationTests.FakeModels.class)
@ExtendWith(OutputCaptureExtension.class)
class AssistantAnswersIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String QUESTIONS = "/api/organizations/{organizationId}/assistant/questions";
	private static final String SHARED_TEXT = "Customers reset their password from Settings, Security.";
	private static final String INTERNAL_TEXT = "Staff can force a reset from the admin console, Users.";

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
	private RecordingChatModel chat;

	@Autowired
	private MeterRegistry meters;

	@BeforeEach
	void resetTheChatModel() {
		chat.prompts.clear();
		chat.answer = prompt -> reply("Go to Settings, Security [1].");
	}

	@Test
	void aCustomerGetsAnAnswerFromDocumentsSharedWithCustomersOnly() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var customer = createMember(alpha, "CUSTOMER");
		// The same text in the three documents: only visibility and publication tell them apart.
		var shared = article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		article(alpha, admin, "Passwords for staff", SHARED_TEXT, "INTERNAL", "PUBLISHED");
		article(alpha, admin, "Passwords (draft)", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "DRAFT");

		ask(alpha, customer, SHARED_TEXT).andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("ANSWERED"))
			.andExpect(jsonPath("$.answer").value("Go to Settings, Security [1]."))
			.andExpect(jsonPath("$.sources.length()").value(1))
			.andExpect(jsonPath("$.sources[0].number").value(1))
			.andExpect(jsonPath("$.sources[0].documentId").value(shared.toString()))
			.andExpect(jsonPath("$.sources[0].documentTitle").value("Passwords"))
			.andExpect(jsonPath("$.sources[0].sourceType").value("ARTICLE"))
			.andExpect(jsonPath("$.sources[0].pageNumber").doesNotExist())
			.andExpect(jsonPath("$.sources[0].excerpt").value(SHARED_TEXT));

		var excerpts = chat.lastExcerpts();
		assertTrue(excerpts.contains("<excerpt number=\"1\" title=\"Passwords\">"));
		assertFalse(excerpts.contains("number=\"2\""), "one excerpt only");
		assertFalse(excerpts.contains("Passwords for staff"), "an internal document never reaches a customer's prompt");
		assertFalse(excerpts.contains("(draft)"), "nor a draft");
	}

	@Test
	void theStaffGetAnswersFromSharedAndInternalDocuments() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var shared = article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		var internal = article(alpha, admin, "Passwords for staff", SHARED_TEXT, "INTERNAL", "PUBLISHED");
		chat.answer = prompt -> reply("Go to Settings, Security [1][2].");

		for (var role : List.of("AGENT", "ADMIN", "OWNER")) {
			var member = role.equals("ADMIN") ? admin : createMember(alpha, role);
			var body = ask(alpha, member, SHARED_TEXT).andExpect(status().isOk())
				.andExpect(jsonPath("$.outcome").value("ANSWERED"))
				.andReturn()
				.getResponse()
				.getContentAsString();

			List<String> documents = JsonPath.read(body, "$.sources[*].documentId");
			assertEquals(Set.of(internal.toString(), shared.toString()), Set.copyOf(documents), role);
			List<Integer> numbers = JsonPath.read(body, "$.sources[*].number");
			assertEquals(List.of(1, 2), numbers);
			var excerpts = chat.lastExcerpts();
			assertTrue(excerpts.contains("title=\"Passwords for staff\">\n" + SHARED_TEXT), role);
			assertTrue(excerpts.contains("title=\"Passwords\">\n" + SHARED_TEXT), role);
		}
	}

	@Test
	void nobodyGetsTheDocumentsOfAnotherOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var alphaAdmin = createMember(alpha, "ADMIN");
		var betaAdmin = createMember(beta, "ADMIN");
		var betaCustomer = createMember(beta, "CUSTOMER");
		// The same text in both organizations: only the organization tells them apart.
		var alphaShared = article(alpha, alphaAdmin, "Alpha passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS",
				"PUBLISHED");
		article(alpha, alphaAdmin, "Alpha internal", SHARED_TEXT, "INTERNAL", "PUBLISHED");
		var betaShared = article(beta, betaAdmin, "Beta passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS",
				"PUBLISHED");

		for (var member : List.of(betaAdmin, betaCustomer)) {
			ask(beta, member, SHARED_TEXT).andExpect(status().isOk())
				.andExpect(jsonPath("$.sources.length()").value(1))
				.andExpect(jsonPath("$.sources[0].documentId").value(betaShared.toString()));
			var excerpts = chat.lastExcerpts();
			assertTrue(excerpts.contains("Beta passwords"));
			assertFalse(excerpts.contains("Alpha"), "no excerpt of Alpha reaches Beta's prompt");
		}

		chat.prompts.clear();
		ask(alpha, betaAdmin, SHARED_TEXT).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("The organization was not found."))
			.andExpect(content(not(containsString(alphaShared.toString()))));
		ask(UUID.randomUUID(), betaAdmin, SHARED_TEXT).andExpect(status().isNotFound());
		mockMvc.perform(post(QUESTIONS, alpha).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(SHARED_TEXT, null))).andExpect(status().isUnauthorized());
		assertTrue(chat.prompts.isEmpty(), "nothing about Alpha reached the model");
	}

	@Test
	void thePromptCarriesNoIdsEmailsOrRolesAndAnswersInTheLanguageOfTheInterface() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var customer = createMember(alpha, "CUSTOMER");
		var shared = article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");

		ask(alpha, customer, "  " + SHARED_TEXT + "\n", "es").andExpect(status().isOk());

		var prompt = chat.prompts.get(chat.prompts.size() - 1);
		var instructions = prompt.getInstructions().get(0).getText();
		var message = prompt.getInstructions().get(1).getText();
		assertTrue(instructions.endsWith("Answer in Spanish, whatever the language of the excerpts."));
		assertTrue(message.endsWith("<question>\n" + SHARED_TEXT + "\n</question>"), "the question, stripped");
		var everything = instructions + message;
		for (var secret : List.of(alpha.toString(), shared.toString(), customer.userId().toString(),
				customer.email(), "CUSTOMER", "ADMIN", "AGENT", "OWNER")) {
			assertFalse(everything.contains(secret), secret);
		}
	}

	@Test
	void withoutAnyAuthorizedExcerptTheModelIsNotAsked() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var customer = createMember(alpha, "CUSTOMER");
		// Only internal knowledge: a customer has nothing to be answered with.
		article(alpha, admin, "Passwords for staff", INTERNAL_TEXT, "INTERNAL", "PUBLISHED");

		ask(alpha, customer, INTERNAL_TEXT).andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("NO_EVIDENCE"))
			.andExpect(jsonPath("$.answer").doesNotExist())
			.andExpect(jsonPath("$.sources.length()").value(0));

		assertTrue(chat.prompts.isEmpty());
	}

	@Test
	void excerptsFarFromTheQuestionAreNotSentAndWithoutOthersTheModelIsNotAsked(CapturedOutput output)
			throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		// Readable by the admin, but unrelated to the question: far beyond the maximum distance.
		article(alpha, admin, "Billing", "Invoices are sent on the first day of each month.", "INTERNAL", "PUBLISHED");

		ask(alpha, admin, SHARED_TEXT).andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("NO_EVIDENCE"))
			.andExpect(jsonPath("$.sources.length()").value(0));

		assertTrue(chat.prompts.isEmpty());
		assertTrue(logLine(output, alpha).contains("outcome=NO_EVIDENCE"));
		assertTrue(logLine(output, alpha).contains("retrieved=1 excerpts=0 cited=0"));
		assertTrue(logLine(output, alpha).contains("reason=NO_EXCERPTS"));

		article(alpha, admin, "Passwords", SHARED_TEXT, "INTERNAL", "PUBLISHED");
		ask(alpha, admin, SHARED_TEXT).andExpect(status().isOk()).andExpect(jsonPath("$.sources.length()").value(1));
		assertFalse(chat.lastExcerpts().contains("Billing"), "only the close excerpt is sent");
	}

	@Test
	void whenTheModelFindsNoAnswerInTheExcerptsThereIsNoEvidence(CapturedOutput output) throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		chat.answer = prompt -> reply("NO_EVIDENCE");

		ask(alpha, admin, SHARED_TEXT).andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("NO_EVIDENCE"))
			.andExpect(jsonPath("$.answer").doesNotExist())
			.andExpect(jsonPath("$.sources.length()").value(0));

		assertEquals(1, chat.prompts.size());
		assertTrue(logLine(output, alpha).contains("reason=MODEL_FOUND_NONE"));
	}

	@Test
	void anAnswerThatCitesNoExcerptIsNotPresentedAsBacked(CapturedOutput output) throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");

		for (var uncited : List.of("Call our hotline at 555-0100.", "Call our hotline [7].")) {
			chat.answer = prompt -> reply(uncited);

			ask(alpha, admin, SHARED_TEXT).andExpect(status().isOk())
				.andExpect(jsonPath("$.outcome").value("NO_EVIDENCE"))
				.andExpect(jsonPath("$.answer").doesNotExist())
				.andExpect(content(not(containsString("hotline"))));
		}
		assertTrue(logLine(output, alpha).contains("reason=UNCITED"));
	}

	@Test
	void citationsOfExcerptsThatWereNotSentAreRemoved(CapturedOutput output) throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var shared = article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		chat.answer = prompt -> reply("Go to Settings [1][4]. Then call us [9].");

		ask(alpha, admin, SHARED_TEXT).andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("ANSWERED"))
			.andExpect(jsonPath("$.answer").value("Go to Settings [1]. Then call us."))
			.andExpect(jsonPath("$.sources.length()").value(1))
			.andExpect(jsonPath("$.sources[0].documentId").value(shared.toString()));

		assertTrue(logLine(output, alpha).contains("cited=1 removedCitations=2"));
	}

	@Test
	void badQuestionsAndLanguagesAre400WithoutAskingTheModel() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");

		ask(alpha, agent, "a".repeat(1001)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("The question must have between 1 and 1000 characters."));
		ask(alpha, agent, "   ").andExpect(status().isBadRequest());
		ask(alpha, agent, SHARED_TEXT, "fr").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("The language must be en or es."));
		mockMvc.perform(post(QUESTIONS, alpha).session(agent.session()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isBadRequest());

		assertTrue(chat.prompts.isEmpty());
	}

	@Test
	void overTheLimitTheAnswerIs429WithRetryAfter() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var customer = createMember(alpha, "CUSTOMER");
		article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		for (int i = 0; i < 3; i++) {
			ask(alpha, customer, SHARED_TEXT).andExpect(status().isOk());
		}
		chat.prompts.clear();

		var body = ask(alpha, customer, SHARED_TEXT).andExpect(status().isTooManyRequests())
			.andExpect(header().exists("Retry-After"))
			.andExpect(jsonPath("$.limit").value("MEMBER_DAILY"))
			.andExpect(jsonPath("$.detail").value("The assistant has reached its limit of questions. Ask again later."))
			.andReturn();

		var retryAfter = Long.parseLong(body.getResponse().getHeader("Retry-After"));
		assertTrue(retryAfter >= 1 && retryAfter <= 25 * 3600, "until the next midnight Pacific time");
		assertTrue(chat.prompts.isEmpty());
	}

	@Test
	void aFailingOrSilentModelIs503WithoutTheQuestion() throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");

		chat.answer = prompt -> {
			throw new ServerException(503, "UNAVAILABLE", "high demand for " + SHARED_TEXT);
		};
		ask(alpha, admin, SHARED_TEXT).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.detail").value("The assistant is not available now."))
			.andExpect(content(not(containsString("Security"))));
		assertEquals(1, chat.prompts.size(), "no retry");

		chat.answer = prompt -> reply("   ");
		ask(alpha, admin, SHARED_TEXT).andExpect(status().isServiceUnavailable());
	}

	@Test
	void eachQuestionLeavesOneLogLineAndMetricsWithoutContent(CapturedOutput output) throws Exception {
		var alpha = createOrganization();
		var admin = createMember(alpha, "ADMIN");
		var customer = createMember(alpha, "CUSTOMER");
		article(alpha, admin, "Passwords", SHARED_TEXT, "SHARED_WITH_CUSTOMERS", "PUBLISHED");
		var answered = meters.counter("vernudesk.assistant.questions", "outcome", "ANSWERED", "role", "CUSTOMER")
			.count();
		chat.answer = prompt -> reply("Secret answer text [1].");

		ask(alpha, customer, SHARED_TEXT).andExpect(status().isOk());

		var line = output.getOut()
			.lines()
			.filter(l -> l.contains("Assistant question:") && l.contains(alpha.toString()))
			.collect(Collectors.toList());
		assertEquals(1, line.size(), output.getOut());
		var logged = line.get(0);
		assertTrue(logged.contains("outcome=ANSWERED organization=" + alpha + " role=CUSTOMER "
				+ "model=gemini-3.5-flash-lite retrieved=1 excerpts=1 cited=1 removedCitations=0 inputTokens=40 "
				+ "outputTokens=6 thinkingTokens=-"),
				logged);
		assertTrue(logged.contains("finishReason=STOP reason=-"), logged);
		for (var content : List.of(SHARED_TEXT, "Secret answer", "Passwords", customer.email(),
				customer.userId().toString())) {
			assertFalse(logged.contains(content), content);
		}
		assertEquals(answered + 1,
				meters.counter("vernudesk.assistant.questions", "outcome", "ANSWERED", "role", "CUSTOMER").count());
		assertTrue(meters.find("vernudesk.assistant.model").timer().count() > 0);
		assertTrue(meters.find("vernudesk.assistant.tokens").tag("kind", "input").summary().count() > 0);
	}

	// --- Helpers -------------------------------------------------------------------------------

	/** The last log line of a question about this organization. */
	private static String logLine(CapturedOutput output, UUID organizationId) {
		var lines = output.getOut()
			.lines()
			.filter(line -> line.contains("Assistant question:") && line.contains(organizationId.toString()))
			.toList();
		assertFalse(lines.isEmpty(), output.getOut());
		return lines.get(lines.size() - 1);
	}

	private record Member(UUID userId, UUID membershipId, String email, MockHttpSession session) {
	}

	private ResultActions ask(UUID organizationId, Member member, String question) throws Exception {
		return ask(organizationId, member, question, null);
	}

	private ResultActions ask(UUID organizationId, Member member, String question, String language)
			throws Exception {
		return mockMvc.perform(post(QUESTIONS, organizationId).session(member.session())
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(question, language)));
	}

	private static String json(String question, String language) {
		var escaped = question.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
		return language == null ? "{\"question\": \"%s\"}".formatted(escaped)
				: "{\"question\": \"%s\", \"language\": \"%s\"}".formatted(escaped, language);
	}

	private static org.springframework.test.web.servlet.ResultMatcher content(
			org.hamcrest.Matcher<? super String> matcher) {
		return org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(matcher);
	}

	private static ChatResponse reply(String text) {
		var generation = new Generation(new AssistantMessage(text),
				ChatGenerationMetadata.builder().finishReason("STOP").build());
		return new ChatResponse(List.of(generation),
				ChatResponseMetadata.builder().usage(new DefaultUsage(40, 6)).build());
	}

	/**
	 * A published or draft article with one chunk and its vector, as the indexer would leave it.
	 * Written directly, since the indexer is internal to {@code knowledge}.
	 */
	private UUID article(UUID organizationId, Member creator, String title, String body, String visibility,
			String publication) {
		return transactionTemplate.execute(transaction -> {
			bind(organizationId);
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
					Arrays.toString(FakeModels.vectorOf(body)));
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
		var membershipId = transactionTemplate.execute(transaction -> {
			bind(organizationId);
			return jdbcTemplate.queryForObject("""
					INSERT INTO organizations.organization_memberships (organization_id, user_id, role)
					VALUES (?, ?, ?) RETURNING id""", UUID.class, organizationId, userId, role);
		});
		var login = mockMvc.perform(post("/api/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return new Member(userId, membershipId, email, (MockHttpSession) login.getRequest().getSession(false));
	}

	/** Same transaction-local setting as {@code OrganizationDatabaseContext}, which is internal to its module. */
	private void bind(UUID organizationId) {
		jdbcTemplate.queryForObject("SELECT set_config('app.current_organization_id', ?, true)", String.class,
				organizationId.toString());
	}

	/** A chat model that records every prompt and answers as the test says. */
	static class RecordingChatModel implements ChatModel {

		final List<Prompt> prompts = new CopyOnWriteArrayList<>();
		volatile Function<Prompt, ChatResponse> answer;

		@Override
		public ChatResponse call(Prompt prompt) {
			prompts.add(prompt);
			return answer.apply(prompt);
		}

		String lastMessage() {
			return prompts.get(prompts.size() - 1).getInstructions().get(1).getText();
		}

		/** The excerpts of the last message, without the question. */
		String lastExcerpts() {
			var message = lastMessage();
			return message.substring(0, message.indexOf("<question>"));
		}
	}

	/** The models of this test: no network and no key. */
	@TestConfiguration(proxyBeanMethods = false)
	static class FakeModels {

		static final int DIMENSIONS = 768;

		@Bean
		RecordingChatModel recordingChatModel() {
			return new RecordingChatModel();
		}

		/** The same vector for the same text, so a question equal to a chunk finds it at distance zero. */
		@Bean
		EmbeddingModel deterministicEmbeddingModel() {
			return new EmbeddingModel() {

				@Override
				public EmbeddingResponse call(EmbeddingRequest request) {
					var embeddings = new ArrayList<Embedding>();
					IntStream.range(0, request.getInstructions().size())
						.forEach(i -> embeddings.add(new Embedding(vectorOf(request.getInstructions().get(i)), i)));
					return new EmbeddingResponse(embeddings);
				}

				@Override
				public float[] embed(Document document) {
					return vectorOf(document.getText());
				}

				@Override
				public int dimensions() {
					return DIMENSIONS;
				}
			};
		}

		static float[] vectorOf(String text) {
			var random = new Random(Arrays.hashCode(text.getBytes(StandardCharsets.UTF_8)));
			var vector = new float[DIMENSIONS];
			for (int i = 0; i < vector.length; i++) {
				vector[i] = random.nextFloat() * 2 - 1;
			}
			return vector;
		}
	}
}
