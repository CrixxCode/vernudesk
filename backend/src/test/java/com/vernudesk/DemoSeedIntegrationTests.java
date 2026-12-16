package com.vernudesk;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The local demo seed ({@code docker/postgres/dev-seed/demo-data.sql}) applies cleanly on top of
 * the migrations, is idempotent and gives one account per role: OWNER, ADMIN, AGENT and CUSTOMER
 * of the demo organization, and a PLATFORM_OPERATOR without membership. Keeps the script in step
 * with the schema.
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

	/** Email of each member of the demo organization and its role there. */
	private static final Map<String, String> MEMBERS = Map.of(
			"owner@demo.vernudesk.test", "OWNER",
			"admin@demo.vernudesk.test", "ADMIN",
			"agent@demo.vernudesk.test", "AGENT",
			"customer@demo.vernudesk.test", "CUSTOMER");

	private static final String OPERATOR_EMAIL = "operator@demo.vernudesk.test";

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
		var users = "'%s', '%s', '%s', '%s', '%s'".formatted(OWNER_ID, ADMIN_ID, AGENT_ID, CUSTOMER_ID, OPERATOR_ID);
		try (var owner = TestDatabase.ownerConnection()) {
			owner.setAutoCommit(false);
			try (var statement = owner.createStatement()) {
				statement.execute("DELETE FROM organizations.platform_user_roles WHERE user_id IN (%s)".formatted(users));
				statement.execute("SELECT set_config('app.current_organization_id', '%s', true)"
					.formatted(ORGANIZATION_ID));
				statement.execute("DELETE FROM organizations.organization_memberships WHERE organization_id = '%s'"
					.formatted(ORGANIZATION_ID));
				statement.execute("DELETE FROM organizations.organizations WHERE id = '%s'".formatted(ORGANIZATION_ID));
				statement.execute("DELETE FROM identity.user_password_credentials WHERE user_id IN (%s)".formatted(users));
				statement.execute("DELETE FROM identity.users WHERE id IN (%s)".formatted(users));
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
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id").value(ORGANIZATION_ID))
				.andExpect(jsonPath("$[0].slug").value("demo"))
				.andExpect(jsonPath("$[0].role").value(member.getValue()));
		}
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
