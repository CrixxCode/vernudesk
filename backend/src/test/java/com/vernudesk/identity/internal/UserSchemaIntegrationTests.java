package com.vernudesk.identity.internal;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Constraints of the global {@code identity.users} table (VD-S1-02), checked as the application role. */
@SpringBootTest
class UserSchemaIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void createsActiveUserWithUuidVersion7() {
		var id = insertUser(uniqueEmail(), "Ada");

		assertEquals(7, id.version());
		assertEquals("ACTIVE",
				jdbcTemplate.queryForObject("SELECT status FROM identity.users WHERE id = ?", String.class, id));
	}

	@Test
	void usersAreGlobalAndReadableWithoutOrganizationContext() {
		var id = insertUser(uniqueEmail(), "Grace");

		assertEquals(1, jdbcTemplate.queryForObject("SELECT count(*) FROM identity.users WHERE id = ?", Integer.class, id));
	}

	@Test
	void rejectsDuplicateNormalizedEmail() {
		var email = uniqueEmail();
		insertUser(email, "First");

		assertViolates("uq_users_email_normalized", () -> insertUser(email, "Second"));
	}

	@Test
	void rejectsEmailThatIsNotNormalized() {
		assertViolates("ck_users_email_normalized", () -> insertUser("Mixed.Case@Example.com", "Upper"));
		assertViolates("ck_users_email_normalized", () -> insertUser(" padded@example.com", "Padded"));
		assertViolates("ck_users_email_normalized", () -> insertUser("no-at-sign.example.com", "Invalid"));
	}

	@Test
	void rejectsBlankDisplayNameAndUnknownStatus() {
		assertViolates("ck_users_display_name", () -> insertUser(uniqueEmail(), "  "));
		assertViolates("ck_users_status", () -> jdbcTemplate.update(
				"INSERT INTO identity.users (email_normalized, display_name, status) VALUES (?, 'Blocked', 'BANNED')",
				uniqueEmail()));
	}

	private UUID insertUser(String email, String displayName) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, ?) RETURNING id", UUID.class,
				email, displayName);
	}

	private static String uniqueEmail() {
		return "user-" + UUID.randomUUID() + "@example.com";
	}

	private static void assertViolates(String constraint, Runnable action) {
		var error = assertThrows(DataAccessException.class, action::run);
		var cause = error.getMostSpecificCause().getMessage();
		assertTrue(cause.contains(constraint), cause);
	}
}
