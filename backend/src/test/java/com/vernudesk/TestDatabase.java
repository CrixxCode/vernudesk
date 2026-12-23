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
 * Shared PostgreSQL container for integration tests, with the same image and initialisation
 * scripts (roles, then the pgvector extension) as the local Compose environment. The backend connects as the unprivileged application role and
 * Flyway migrates as the owner role, exactly as in {@code application-local.properties}.
 */
public final class TestDatabase {

	public static final String OWNER_USER = "vernudesk_owner";
	public static final String APP_USER = "vernudesk_app";
	private static final String OWNER_PASSWORD = "owner-test-only";
	private static final String APP_PASSWORD = "app-test-only";

	private static final Path INIT_SCRIPTS = Path.of("..", "docker", "postgres", "initdb");
	private static final Path ROLE_SCRIPT = INIT_SCRIPTS.resolve("10-create-roles.sh");
	private static final Path EXTENSION_SCRIPT = INIT_SCRIPTS.resolve("20-create-extensions.sh");

	/** PostgreSQL 17 with pgvector 0.8.7, the image of compose.yaml (ADR-0011, VD-047). */
	private static final DockerImageName IMAGE = DockerImageName.parse("pgvector/pgvector:0.8.7-pg17-bookworm")
		.asCompatibleSubstituteFor("postgres");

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
		// Tests never call Gemini, even when GEMINI_API_KEY is in the environment: they use fake
		// models (ADR-0011, ADR-0013).
		registry.add("vernudesk.knowledge.embeddings.api-key", () -> "");
		registry.add("vernudesk.assistant.chat.api-key", () -> "");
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
		for (var script : new Path[] { ROLE_SCRIPT, EXTENSION_SCRIPT }) {
			if (!Files.isRegularFile(script)) {
				throw new IllegalStateException("Initialisation script not found at " + script.toAbsolutePath()
						+ "; run the tests from the backend directory");
			}
		}
		var container = new PostgreSQLContainer(IMAGE)
				.withEnv("DB_OWNER_USER", OWNER_USER)
				.withEnv("DB_OWNER_PASSWORD", OWNER_PASSWORD)
				.withEnv("DB_APP_USER", APP_USER)
				.withEnv("DB_APP_PASSWORD", APP_PASSWORD)
				.withCopyFileToContainer(MountableFile.forHostPath(ROLE_SCRIPT),
						"/docker-entrypoint-initdb.d/10-create-roles.sh")
				.withCopyFileToContainer(MountableFile.forHostPath(EXTENSION_SCRIPT),
						"/docker-entrypoint-initdb.d/20-create-extensions.sh");
		container.start();
		return container;
	}
}
