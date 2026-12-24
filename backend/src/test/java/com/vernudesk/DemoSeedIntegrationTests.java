package com.vernudesk;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The local demo seed ({@code docker/postgres/dev-seed/demo-data.sql}) applies cleanly on top of
 * the migrations, is idempotent and gives one account per role: OWNER, ADMIN, AGENT and CUSTOMER
 * of the demo organization, and a PLATFORM_OPERATOR without membership; a second organization,
 * harbor, where the demo agent is a customer; and a published knowledge base in each one, queued
 * for indexing. Keeps the script in step with the schema.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DemoSeedIntegrationTests {

	private static final Path SEED_SCRIPT = Path.of("..", "docker", "postgres", "dev-seed", "demo-data.sql");

	private static final String ORGANIZATION_ID = "01a25d08-b68e-7c42-b1c9-7b919407a02e";
	private static final String PASSWORD = "VernuDesk-Demo-2026";

	private static final String OWNER_ID = "01a25d37-0766-7060-ad79-c19839a64977";
	private static final String ADMIN_ID = "01a25d08-b68d-77d2-a68d-de74f6806032";
	private static final String AGENT_ID = "01a25d37-0767-71dc-b558-657213327da8";
	private static final String CUSTOMER_ID = "01a25d37-0768-7f7f-9f6a-2a7f80b4a349";
	private static final String OPERATOR_ID = "01a25d37-0769-721c-a267-abaf777b6145";

	private static final String HARBOR_ID = "01a2a570-8a96-7853-8064-721dcee54359";
	private static final String HARBOR_OWNER_ID = "01a2a570-8a97-7949-803a-8d13d824214d";
	private static final String HARBOR_CUSTOMER_ID = "01a2a570-8a98-70b6-8a45-f91f23ed0a3a";

	/** The demo article about refunds, shared with customers. */
	private static final String REFUNDS_ID = "01a2a570-8a99-7df4-96f5-1f2f7ac2a866";

	/** Email of each member of the demo organization and its role there. */
	private static final Map<String, String> MEMBERS = Map.of(
			"owner@demo.vernudesk.test", "OWNER",
			"admin@demo.vernudesk.test", "ADMIN",
			"agent@demo.vernudesk.test", "AGENT",
			"customer@demo.vernudesk.test", "CUSTOMER");

	private static final String OPERATOR_EMAIL = "operator@demo.vernudesk.test";

	private static final String USERS = "'%s', '%s', '%s', '%s', '%s', '%s', '%s'".formatted(OWNER_ID, ADMIN_ID,
			AGENT_ID, CUSTOMER_ID, OPERATOR_ID, HARBOR_OWNER_ID, HARBOR_CUSTOMER_ID);

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private MockMvc mockMvc;

	/** Connects as the application role. */
	@Autowired
	private JdbcTemplate jdbcTemplate;

	@AfterEach
	void removeDemoData() throws SQLException {
		try (var owner = TestDatabase.ownerConnection()) {
			owner.setAutoCommit(false);
			try (var statement = owner.createStatement()) {
				statement.execute("DELETE FROM organizations.platform_user_roles WHERE user_id IN (%s)".formatted(USERS));
				for (var organizationId : List.of(ORGANIZATION_ID, HARBOR_ID)) {
					statement.execute("SELECT set_config('app.current_organization_id', '%s', true)"
						.formatted(organizationId));
					// Chunks, vectors and indexing jobs go with their documents (ON DELETE CASCADE).
					statement.execute("DELETE FROM knowledge.knowledge_documents WHERE organization_id = '%s'"
						.formatted(organizationId));
					statement.execute("DELETE FROM organizations.organization_memberships WHERE organization_id = '%s'"
						.formatted(organizationId));
					statement.execute("DELETE FROM organizations.organizations WHERE id = '%s'".formatted(organizationId));
				}
				statement.execute("DELETE FROM identity.user_password_credentials WHERE user_id IN (%s)".formatted(USERS));
				statement.execute("DELETE FROM identity.users WHERE id IN (%s)".formatted(USERS));
			}
			owner.commit();
		}
	}

	@Test
	void eachMemberSignsInAndSeesItsRoleInTheDemoOrganization() throws Exception {
		runSeed();

		for (var member : MEMBERS.entrySet()) {
			mockMvc.perform(get("/api/organizations").session(signIn(member.getKey())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.slug == 'demo')].id").value(ORGANIZATION_ID))
				.andExpect(jsonPath("$[?(@.slug == 'demo')].role").value(member.getValue()));
		}
	}

	@Test
	void theSecondOrganizationHasItsOwnMembersAndTheAgentIsACustomerThere() throws Exception {
		runSeed();

		mockMvc.perform(get("/api/organizations").session(signIn("owner@harbor.vernudesk.test")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(HARBOR_ID))
			.andExpect(jsonPath("$[0].slug").value("harbor"))
			.andExpect(jsonPath("$[0].role").value("OWNER"));
		mockMvc.perform(get("/api/organizations").session(signIn("customer@harbor.vernudesk.test")))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].role").value("CUSTOMER"));
		mockMvc.perform(get("/api/organizations").session(signIn("agent@demo.vernudesk.test")))
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[?(@.slug == 'demo')].role").value("AGENT"))
			.andExpect(jsonPath("$[?(@.slug == 'harbor')].role").value("CUSTOMER"));
		for (var email : List.of("owner@demo.vernudesk.test", "admin@demo.vernudesk.test",
				"customer@demo.vernudesk.test")) {
			mockMvc.perform(get("/api/organizations").session(signIn(email))).andExpect(jsonPath("$", hasSize(1)));
		}
	}

	@Test
	void eachOrganizationHasAPublishedKnowledgeBaseQueuedForIndexing() throws Exception {
		runSeed();

		var documents = documents();
		assertEquals(Map.of("demo INTERNAL", 3, "demo SHARED_WITH_CUSTOMERS", 5, "harbor INTERNAL", 1,
				"harbor SHARED_WITH_CUSTOMERS", 2), countsByOrganizationAndVisibility(documents));
		for (var document : documents) {
			assertEquals("PUBLISHED", document.get("publication_status"), document.toString());
			assertEquals("PENDING", document.get("indexing_status"), document.toString());
			assertEquals(document.get("indexing_generation"), document.get("job_generation"), document.toString());
		}
		// Readers see them through the API, each according to the visibility (ADR-0006).
		mockMvc.perform(get("/api/organizations/{id}/knowledge/documents", ORGANIZATION_ID)
			.session(signIn("customer@demo.vernudesk.test"))).andExpect(jsonPath("$", hasSize(5)));
		mockMvc.perform(get("/api/organizations/{id}/knowledge/documents", ORGANIZATION_ID)
			.session(signIn("agent@demo.vernudesk.test"))).andExpect(jsonPath("$", hasSize(8)));
		mockMvc.perform(get("/api/organizations/{id}/knowledge/documents", HARBOR_ID)
			.session(signIn("agent@demo.vernudesk.test"))).andExpect(jsonPath("$", hasSize(2)));
	}

	@Test
	void platformOperatorHasThePlatformRoleAndNoOrganization() throws Exception {
		runSeed();

		mockMvc.perform(get("/api/organizations").session(signIn(OPERATOR_EMAIL)))
			.andExpect(status().isOk())
			.andExpect(content().json("[]"));
		assertEquals(List.of(OPERATOR_ID), jdbcTemplate.queryForList("""
				SELECT pur.user_id::text FROM organizations.platform_user_roles pur
				JOIN organizations.roles r ON r.id = pur.role_id
				WHERE r.scope = 'PLATFORM' AND r.code = 'PLATFORM_OPERATOR'
				  AND pur.user_id IN (?::uuid, ?::uuid, ?::uuid, ?::uuid, ?::uuid)""", String.class,
				OWNER_ID, ADMIN_ID, AGENT_ID, CUSTOMER_ID, OPERATOR_ID));
	}

	@Test
	void seedIsIdempotentAndRestoresTheDemoState() throws Exception {
		runSeed();
		try (var owner = TestDatabase.ownerConnection()) {
			owner.setAutoCommit(false);
			try (var statement = owner.createStatement()) {
				statement.execute("UPDATE identity.users SET status = 'DISABLED' WHERE id = '%s'".formatted(ADMIN_ID));
				statement.execute("SELECT set_config('app.current_organization_id', '%s', true)"
					.formatted(ORGANIZATION_ID));
				statement.execute("""
						UPDATE organizations.organization_memberships SET role = 'CUSTOMER', status = 'DISABLED'
						WHERE organization_id = '%s' AND user_id = '%s'""".formatted(ORGANIZATION_ID, ADMIN_ID));
			}
			owner.commit();
		}

		runSeed();

		mockMvc.perform(get("/api/organizations").session(signIn("admin@demo.vernudesk.test")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].role").value("ADMIN"));
		assertEquals(5, jdbcTemplate.queryForObject(
				"SELECT count(*) FROM identity.users WHERE email_normalized LIKE '%@demo.vernudesk.test'", Integer.class));
		assertEquals(2, jdbcTemplate.queryForObject(
				"SELECT count(*) FROM identity.users WHERE email_normalized LIKE '%@harbor.vernudesk.test'", Integer.class));
	}

	@Test
	void runningTheSeedAgainRestoresAChangedArticleAndLeavesTheOthersAsTheyAre() throws Exception {
		runSeed();
		try (var owner = TestDatabase.ownerConnection()) {
			owner.setAutoCommit(false);
			try (var statement = owner.createStatement()) {
				statement.execute("SELECT set_config('app.current_organization_id', '%s', true)"
					.formatted(ORGANIZATION_ID));
				// As if the article had been indexed, and then edited and made internal from the library.
				statement.execute("UPDATE knowledge.knowledge_documents SET body = 'Changed', visibility = 'INTERNAL', "
						+ "indexing_status = 'INDEXED', indexed_at = now() WHERE id = '%s'".formatted(REFUNDS_ID));
				statement.execute("INSERT INTO knowledge.knowledge_chunks (organization_id, document_id, chunk_index, "
						+ "content) VALUES ('%s', '%s', 0, 'Changed')".formatted(ORGANIZATION_ID, REFUNDS_ID));
				statement.execute("DELETE FROM knowledge.indexing_jobs WHERE document_id = '%s'".formatted(REFUNDS_ID));
			}
			owner.commit();
		}

		runSeed();

		var documents = documents();
		var refunds = documents.stream().filter(d -> d.get("id").equals(REFUNDS_ID)).findFirst().orElseThrow();
		assertEquals("SHARED_WITH_CUSTOMERS", refunds.get("visibility"));
		assertEquals("PENDING", refunds.get("indexing_status"));
		assertEquals(1L, refunds.get("indexing_generation"));
		assertEquals(1L, refunds.get("job_generation"));
		assertEquals(0L, refunds.get("chunks"));
		assertTrue(((String) refunds.get("body")).startsWith("Puedes pedir el reembolso"));
		// The other articles were not touched: same generation, no new indexing.
		for (var document : documents) {
			if (!document.get("id").equals(REFUNDS_ID)) {
				assertEquals(0L, document.get("indexing_generation"), document.toString());
			}
		}
	}

	/** Every document of the two demo organizations, with its job and chunk count, read as the owner role. */
	private static List<Map<String, Object>> documents() throws SQLException {
		var rows = new ArrayList<Map<String, Object>>();
		try (var owner = TestDatabase.ownerConnection()) {
			owner.setAutoCommit(false);
			try (var statement = owner.createStatement()) {
				for (var organization : Map.of(ORGANIZATION_ID, "demo", HARBOR_ID, "harbor").entrySet()) {
					statement.execute("SELECT set_config('app.current_organization_id', '%s', true)"
						.formatted(organization.getKey()));
					try (var result = statement.executeQuery("SELECT d.id::text AS id, d.visibility, "
							+ "d.publication_status, d.indexing_status, d.indexing_generation, d.body, "
							+ "j.generation AS job_generation, (SELECT count(*) FROM knowledge.knowledge_chunks c "
							+ "WHERE c.document_id = d.id) AS chunks FROM knowledge.knowledge_documents d "
							+ "LEFT JOIN knowledge.indexing_jobs j ON j.document_id = d.id")) {
						while (result.next()) {
							var row = new HashMap<String, Object>();
							row.put("organization", organization.getValue());
							row.put("id", result.getString("id"));
							row.put("visibility", result.getString("visibility"));
							row.put("publication_status", result.getString("publication_status"));
							row.put("indexing_status", result.getString("indexing_status"));
							row.put("indexing_generation", result.getLong("indexing_generation"));
							row.put("body", result.getString("body"));
							row.put("job_generation",
									result.getObject("job_generation") == null ? null : result.getLong("job_generation"));
							row.put("chunks", result.getLong("chunks"));
							rows.add(row);
						}
					}
				}
			}
			owner.commit();
		}
		return rows;
	}

	private static Map<String, Integer> countsByOrganizationAndVisibility(List<Map<String, Object>> documents) {
		var counts = new HashMap<String, Integer>();
		for (var document : documents) {
			counts.merge(document.get("organization") + " " + document.get("visibility"), 1, Integer::sum);
		}
		return counts;
	}

	/** Runs the script as psql would with the owner role; the script manages its own transaction. */
	private static void runSeed() throws Exception {
		var script = Files.readString(SEED_SCRIPT);
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.execute(script);
		}
	}

	private MockHttpSession signIn(String email) throws Exception {
		var result = mockMvc.perform(post("/api/auth/login").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
			.andExpect(status().isOk())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}
}
