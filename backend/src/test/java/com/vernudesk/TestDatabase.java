package com.vernudesk;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Shared PostgreSQL container for integration tests, initialised with the same role script as
 * the local Compose environment. The backend connects as the unprivileged application role and
 * Flyway migrates as the owner role, exactly as in {@code application-local.properties}.
 */
public final class TestDatabase {

	public static final String OWNER_USER = "vernudesk_owner";
	public static final String APP_USER = "vernudesk_app";
	private static final String OWNER_PASSWORD = "owner-test-only";
	private static final String APP_PASSWORD = "app-test-only";

	private static final Path ROLE_SCRIPT = Path.of("..", "docker", "postgres", "initdb", "10-create-roles.sh");

	private static final PostgreSQLContainer CONTAINER = createContainer();

	/** Inside target/, so that `mvnw clean` removes it. */
	public static final Path STORAGE_ROOT = Path.of("target", "test-storage").toAbsolutePath();

	private TestDatabase() {
	}

	/** Registers the datasource (application role) and Flyway (owner role) connection settings. */
	public static void registerProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", CONTAINER::getJdbcUrl);
		registry.add("spring.datasource.username", () -> APP_USER);
		registry.add("spring.datasource.password", () -> APP_PASSWORD);
		registry.add("spring.flyway.user", () -> OWNER_USER);
		registry.add("spring.flyway.password", () -> OWNER_PASSWORD);
		registry.add("spring.flyway.placeholders.app-role", () -> APP_USER);
		// Every test class registers its own properties, so Spring caches one context (and one pool)
		// per class. Small pools keep the shared container under its connection limit.
		registry.add("spring.datasource.hikari.maximum-pool-size", () -> 4);
		registry.add("spring.datasource.hikari.minimum-idle", () -> 1);
		// Attachments go to a throwaway directory, never to the developer's ./data/storage (ADR-0009).
		registry.add("vernudesk.storage.root", () -> STORAGE_ROOT.toString());
		// The tests run the indexer themselves, so that no background run touches their data (ADR-0010).
		registry.add("vernudesk.knowledge.indexing.scheduler-enabled", () -> "false");
	}

	/** Opens a connection as the owner role, used by tests to create throwaway tables. */
	public static Connection ownerConnection() throws SQLException {
		return DriverManager.getConnection(CONTAINER.getJdbcUrl(), OWNER_USER, OWNER_PASSWORD);
	}

	/** Opens a raw connection as the application role, outside the Spring connection pool. */
	public static Connection appConnection() throws SQLException {
		return DriverManager.getConnection(CONTAINER.getJdbcUrl(), APP_USER, APP_PASSWORD);
	}

	@SuppressWarnings("resource") // Shared for the whole test JVM; Testcontainers removes it on exit.
	private static PostgreSQLContainer createContainer() {
		if (!Files.isRegularFile(ROLE_SCRIPT)) {
			throw new IllegalStateException("Role script not found at " + ROLE_SCRIPT.toAbsolutePath()
					+ "; run the tests from the backend directory");
		}
		var container = new PostgreSQLContainer(DockerImageName.parse("postgres:17.12-alpine3.23"))
				.withEnv("DB_OWNER_USER", OWNER_USER)
				.withEnv("DB_OWNER_PASSWORD", OWNER_PASSWORD)
				.withEnv("DB_APP_USER", APP_USER)
				.withEnv("DB_APP_PASSWORD", APP_PASSWORD)
				.withCopyFileToContainer(MountableFile.forHostPath(ROLE_SCRIPT),
						"/docker-entrypoint-initdb.d/10-create-roles.sh");
		container.start();
		return container;
	}
}
