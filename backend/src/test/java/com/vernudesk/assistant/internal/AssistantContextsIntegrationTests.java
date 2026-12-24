package com.vernudesk.assistant.internal;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;
import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSearch;
import com.vernudesk.knowledge.KnowledgeSearchUnavailableException;
import com.vernudesk.knowledge.KnowledgeSourceType;
import com.vernudesk.organizations.OrganizationNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The context of a question is resolved in the backend before anything is retrieved (VD-S4-03):
 * the organization comes from the call and is only checked, the account from the session, and the
 * role and audience from its membership. A question that fails a check spends nothing: no quota
 * and no request to the embedding provider. Members are real, in PostgreSQL; the knowledge search
 * and the chat model are replaced, since what the search returns to each role is tested in
 * {@code KnowledgeSearchIntegrationTests}.
 */
@SpringBootTest(properties = { "vernudesk.assistant.limits.per-member-per-day=3",
		"vernudesk.assistant.limits.per-organization-per-day=5", "vernudesk.assistant.limits.global-per-minute=10000",
		"vernudesk.assistant.limits.global-per-day=100000" })
@AutoConfigureMockMvc
class AssistantContextsIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private AssistantContexts contexts;

	@Value("${vernudesk.assistant.retrieval.max-distance}")
	private double maxDistance;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@MockitoBean
	private KnowledgeSearch knowledge;

	@MockitoBean
	private AssistantModel model;

	@MockitoSpyBean
	private AssistantLimits limits;

	@BeforeEach
	void modelsAreConfigured() {
		when(model.isAvailable()).thenReturn(true);
		when(knowledge.isAvailable()).thenReturn(true);
	}

	@Test
	void aCustomerAsksAsACustomerOfTheOrganizationOfTheCall() throws Exception {
		var alpha = createOrganization();
		var customer = createMember(alpha, "CUSTOMER");
		var excerpt = excerpt("Open Settings.");
		when(knowledge.search(alpha, "How do I reset my password?", AssistantContexts.MAX_EXCERPTS))
			.thenReturn(List.of(excerpt));

		var context = as(customer, () -> contexts.resolve(alpha, "  How do I reset my password?\n"));

		assertEquals(alpha, context.organizationId());
		assertEquals("CUSTOMER", context.role());
		assertEquals(AssistantContext.Audience.CUSTOMER, context.audience());
		assertEquals("How do I reset my password?", context.question());
		assertEquals(List.of(excerpt), context.excerpts());
		verify(limits).acquire(eq(alpha), any());
	}

	@Test
	void excerptsFartherThanTheMaximumDistanceAreDropped() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var near = excerpt("Open Settings.", 0.05);
		var atTheLimit = excerpt("Choose Security.", maxDistance);
		var far = excerpt("Invoices are sent monthly.", maxDistance + 0.01);
		var unrelated = excerpt("The office is closed on Sundays.", 0.9);
		when(knowledge.search(alpha, "Reset?", AssistantContexts.MAX_EXCERPTS))
			.thenReturn(List.of(near, atTheLimit, far, unrelated));

		var context = as(agent, () -> contexts.resolve(alpha, "Reset?"));

		assertEquals(List.of(near, atTheLimit), context.excerpts());
		assertEquals(4, context.retrieved());
		// Every distance is kept for the log, the dropped ones too.
		assertEquals(List.of(0.05, maxDistance, maxDistance + 0.01, 0.9), context.distances());
	}

	@Test
	void theStaffAskAsStaff() throws Exception {
		var alpha = createOrganization();
		for (var role : List.of("AGENT", "ADMIN", "OWNER")) {
			var member = createMember(alpha, role);

			var context = as(member, () -> contexts.resolve(alpha, "Escalation steps?"));

			assertEquals(role, context.role());
			assertEquals(AssistantContext.Audience.STAFF, context.audience());
		}
	}

	@Test
	void theSameAccountHasTheRoleOfEachOrganization() throws Exception {
		var alpha = createOrganization();
		var beta = createOrganization();
		var agent = createMember(alpha, "AGENT");
		addMembership(beta, agent, "CUSTOMER");

		assertEquals(AssistantContext.Audience.STAFF, as(agent, () -> contexts.resolve(alpha, "Q?")).audience());
		assertEquals(AssistantContext.Audience.CUSTOMER, as(agent, () -> contexts.resolve(beta, "Q?")).audience());
	}

	@Test
	void aQuestionAboutAnotherOrganizationSpendsNothing() throws Exception {
		var alpha = createOrganization();
		var outsider = createMember(createOrganization(), "OWNER");

		assertThrows(OrganizationNotFoundException.class, () -> as(outsider, () -> contexts.resolve(alpha, "Q?")));
		assertThrows(OrganizationNotFoundException.class,
				() -> as(outsider, () -> contexts.resolve(UUID.randomUUID(), "Q?")));
		assertThrows(AuthenticationCredentialsNotFoundException.class, () -> contexts.resolve(alpha, "Q?"));

		verify(limits, never()).acquire(any(), any());
		verify(knowledge, never()).search(any(), anyString(), anyInt());
	}

	@Test
	void aQuestionMustHaveBetweenOneAndOneThousandCharacters() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");

		for (var question : new String[] { null, "", " \n\t ", "a".repeat(1001) }) {
			var refused = assertThrows(InvalidQuestionException.class,
					() -> as(agent, () -> contexts.resolve(alpha, question)));
			assertEquals("The question must have between 1 and 1000 characters", refused.getMessage());
		}
		verify(limits, never()).acquire(any(), any());

		as(agent, () -> contexts.resolve(alpha, "a".repeat(1000)));
		// Characters, not UTF-16 units: an emoji is one character.
		as(agent, () -> contexts.resolve(alpha, "\uD83D\uDE00".repeat(1000)));
	}

	@Test
	void overTheLimitsNothingIsSearched() throws Exception {
		var alpha = createOrganization();
		var ana = createMember(alpha, "CUSTOMER");
		var ben = createMember(alpha, "CUSTOMER");
		for (int i = 0; i < 3; i++) {
			as(ana, () -> contexts.resolve(alpha, "Q?"));
		}

		var refused = assertThrows(AssistantLimitExceededException.class,
				() -> as(ana, () -> contexts.resolve(alpha, "Q?")));
		assertEquals(AssistantLimits.Limit.MEMBER_DAILY, refused.limit());

		as(ben, () -> contexts.resolve(alpha, "Q?"));
		as(ben, () -> contexts.resolve(alpha, "Q?"));
		var organizationFull = assertThrows(AssistantLimitExceededException.class,
				() -> as(ben, () -> contexts.resolve(alpha, "Q?")));
		assertEquals(AssistantLimits.Limit.ORGANIZATION_DAILY, organizationFull.limit());

		verify(knowledge, times(5)).search(eq(alpha), eq("Q?"), anyInt());
	}

	@Test
	void withoutAModelTheAssistantIsUnavailableAndSpendsNothing() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var outsider = createMember(createOrganization(), "AGENT");

		when(model.isAvailable()).thenReturn(false);
		assertThrows(AssistantUnavailableException.class, () -> as(agent, () -> contexts.resolve(alpha, "Q?")));
		assertThrows(OrganizationNotFoundException.class, () -> as(outsider, () -> contexts.resolve(alpha, "Q?")),
				"membership comes first");

		when(model.isAvailable()).thenReturn(true);
		when(knowledge.isAvailable()).thenReturn(false);
		assertThrows(AssistantUnavailableException.class, () -> as(agent, () -> contexts.resolve(alpha, "Q?")));

		verify(limits, never()).acquire(any(), any());
	}

	@Test
	void aFailingSearchIsUnavailable() throws Exception {
		var alpha = createOrganization();
		var agent = createMember(alpha, "AGENT");
		var error = new KnowledgeSearchUnavailableException("The embedding provider did not answer");
		when(knowledge.search(any(), anyString(), anyInt())).thenThrow(error);

		var failure = assertThrows(AssistantUnavailableException.class,
				() -> as(agent, () -> contexts.resolve(alpha, "My card number is 4111")));

		assertSame(error, failure.getCause());
		assertEquals("The knowledge search is not available", failure.getMessage());
	}

	// --- Helpers -------------------------------------------------------------------------------

	private record Member(UUID userId, MockHttpSession session) {
	}

	private static KnowledgeExcerpt excerpt(String content) {
		return excerpt(content, 0.1);
	}

	private static KnowledgeExcerpt excerpt(String content, double distance) {
		return new KnowledgeExcerpt(UUID.randomUUID(), "Passwords", KnowledgeSourceType.ARTICLE, UUID.randomUUID(), 0,
				null, content, distance);
	}

	/** Runs as the member whose session this is, like a request of theirs would. */
	private <T> T as(Member member, Supplier<T> work) {
		var context = (SecurityContext) member.session()
			.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
		SecurityContextHolder.setContext(context);
		try {
			return work.get();
		}
		finally {
			SecurityContextHolder.clearContext();
		}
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
		insertMembership(organizationId, userId, role);
		var login = mockMvc.perform(post("/api/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return new Member(userId, (MockHttpSession) login.getRequest().getSession(false));
	}

	private void addMembership(UUID organizationId, Member member, String role) {
		insertMembership(organizationId, member.userId(), role);
	}

	private void insertMembership(UUID organizationId, UUID userId, String role) {
		transactionTemplate.executeWithoutResult(transaction -> {
			bind(organizationId);
			jdbcTemplate.update(
					"INSERT INTO organizations.organization_memberships (organization_id, user_id, role) VALUES (?, ?, ?)",
					organizationId, userId, role);
		});
	}

	/** Same transaction-local setting as {@code OrganizationDatabaseContext}, which is internal to its module. */
	private void bind(UUID organizationId) {
		jdbcTemplate.queryForObject("SELECT set_config('app.current_organization_id', ?, true)", String.class,
				organizationId.toString());
	}
}
