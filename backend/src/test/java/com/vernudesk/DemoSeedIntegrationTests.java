package com.vernudesk;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The local demo seed ({@code docker/postgres/dev-seed/demo-data.sql}) applies cleanly on top of
 * the migrations, is idempotent and gives a demo account that can sign in and is ADMIN of the
 * demo organization. Keeps the script in step with the schema.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DemoSeedIntegrationTests {

	private static final Path SEED_SCRIPT = Path.of("..", "docker", "postgres", "dev-seed", "demo-data.sql");

	private static final String USER_ID = "01a25d08-b68d-77d2-a68d-de74f6806032";
	private static final String ORGANIZATION_ID = "01a25d08-b68e-7c42-b1c9-7b919407a02e";
	private static final String EMAIL = "admin@demo.vernudesk.test";
	private static final String PASSWORD = "VernuDesk-Demo-2026";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private MockMvc mockMvc;

	@AfterEach
	void removeDemoData() throws SQLException {
		try (var owner = TestDatabase.ownerConnection()) {
			owner.setAutoCommit(false);
			try (var statement = owner.createStatement()) {
				statement.execute("SELECT set_config('app.current_organization_id', '%s', true)"
					.formatted(ORGANIZATION_ID));
				statement.execute("DELETE FROM organizations.organization_memberships WHERE organization_id = '%s'"
					.formatted(ORGANIZATION_ID));
				statement.execute("DELETE FROM organizations.organizations WHERE id = '%s'".formatted(ORGANIZATION_ID));
				statement.execute("DELETE FROM identity.user_password_credentials WHERE user_id = '%s'"
					.formatted(USER_ID));
				statement.execute("DELETE FROM identity.users WHERE id = '%s'".formatted(USER_ID));
			}
			owner.commit();
		}
	}

	@Test
	void demoAccountSignsInAndIsAdminOfTheDemoOrganization() throws Exception {
		runSeed();

		mockMvc.perform(post("/api/auth/login").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, PASSWORD)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(USER_ID))
			.andExpect(jsonPath("$.email").value(EMAIL))
			.andExpect(jsonPath("$.displayName").value("Demo Admin"));

		assertEquals(List.of("demo|ADMIN|ACTIVE"), membershipsVisibleToTheDemoAccount());
	}

	@Test
	void seedIsIdempotentAndRestoresTheDemoState() throws Exception {
		runSeed();
		try (var owner = TestDatabase.ownerConnection()) {
			owner.setAutoCommit(false);
			try (var statement = owner.createStatement()) {
				statement.execute("UPDATE identity.users SET status = 'DISABLED' WHERE id = '%s'".formatted(USER_ID));
				statement.execute("SELECT set_config('app.current_organization_id', '%s', true)"
					.formatted(ORGANIZATION_ID));
				statement.execute("""
						UPDATE organizations.organization_memberships SET role = 'CUSTOMER', status = 'DISABLED'
						WHERE organization_id = '%s'""".formatted(ORGANIZATION_ID));
			}
			owner.commit();
		}

		runSeed();

		assertEquals(List.of("demo|ADMIN|ACTIVE"), membershipsVisibleToTheDemoAccount());
		mockMvc.perform(post("/api/auth/login").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, PASSWORD)))
			.andExpect(status().isOk());
	}

	/** Runs the script as psql would with the owner role; the script manages its own transaction. */
	private static void runSeed() throws Exception {
		var script = Files.readString(SEED_SCRIPT);
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.execute(script);
		}
	}

	/** Reads, as the application role and with only the user context, the demo account's memberships. */
	private static List<String> membershipsVisibleToTheDemoAccount() throws SQLException {
		try (Connection app = TestDatabase.appConnection()) {
			app.setAutoCommit(false);
			try (var statement = app.createStatement()) {
				statement.execute("SELECT set_config('app.current_user_id', '%s', true)".formatted(USER_ID));
				var rows = new ArrayList<String>();
				try (var result = statement.executeQuery("""
						SELECT o.slug, m.role, m.status
						FROM organizations.organization_memberships m
						JOIN organizations.organizations o ON o.id = m.organization_id""")) {
					while (result.next()) {
						rows.add(result.getString(1) + "|" + result.getString(2) + "|" + result.getString(3));
					}
				}
				return rows;
			}
			finally {
				app.rollback();
			}
		}
	}
}
