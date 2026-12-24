package com.vernudesk;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Database foundation (VD-S1-01): migrations, roles, privileges, row-level security and UUID v7. */
@SpringBootTest
class PostgreSqlIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void flywayAppliesMigrationsAsOwnerRole() throws Exception {
		try (var owner = TestDatabase.ownerConnection();
				var statement = owner.createStatement();
				var result = statement.executeQuery(
						"SELECT version, installed_by FROM flyway_schema_history WHERE success ORDER BY installed_rank")) {
			var versions = new java.util.ArrayList<String>();
			while (result.next()) {
				versions.add(result.getString("version"));
				assertEquals(TestDatabase.OWNER_USER, result.getString("installed_by"));
			}
			assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11"), versions);
		}
	}

	@Test
	void backendConnectsAsRoleWithoutSuperuserOrBypassRls() {
		var role = jdbcTemplate.queryForMap(
				"SELECT current_user AS name, rolsuper, rolbypassrls FROM pg_roles WHERE rolname = current_user");

		assertEquals(TestDatabase.APP_USER, role.get("name"));
		assertFalse((Boolean) role.get("rolsuper"));
		assertFalse((Boolean) role.get("rolbypassrls"));
	}

	@Test
	void ownerRoleIsNotSuperuser() {
		var ownerIsSuperuser = jdbcTemplate.queryForObject(
				"SELECT rolsuper OR rolbypassrls FROM pg_roles WHERE rolname = ?", Boolean.class, TestDatabase.OWNER_USER);

		assertFalse(ownerIsSuperuser);
	}

	@Test
	void domainSchemasBelongToOwnerRole() {
		var owners = jdbcTemplate.queryForList(
				"SELECT pg_get_userbyid(nspowner) FROM pg_namespace WHERE nspname IN ('identity', 'organizations', 'tickets', 'knowledge', 'assistant')",
				String.class);

		assertEquals(List.of(TestDatabase.OWNER_USER, TestDatabase.OWNER_USER, TestDatabase.OWNER_USER,
				TestDatabase.OWNER_USER, TestDatabase.OWNER_USER), owners);
	}

	@Test
	void domainTablesBelongToOwnerAndCannotBeTruncatedByApplicationRole() {
		var tables = jdbcTemplate.queryForList("""
				SELECT format('%I.%I', schemaname, tablename) FROM pg_tables
				WHERE schemaname IN ('identity', 'organizations', 'tickets', 'knowledge', 'assistant') AND tableowner = ?""", String.class,
				TestDatabase.OWNER_USER);
		var foreignOwned = jdbcTemplate.queryForObject("""
				SELECT count(*) FROM pg_tables
				WHERE schemaname IN ('identity', 'organizations', 'tickets', 'knowledge', 'assistant') AND tableowner <> ?""", Integer.class,
				TestDatabase.OWNER_USER);

		assertTrue(tables.containsAll(List.of("identity.users", "organizations.organizations",
				"organizations.organization_memberships", "organizations.organization_invitations",
				"organizations.roles", "organizations.permissions", "organizations.role_permissions",
				"organizations.platform_user_roles", "tickets.tickets", "tickets.ticket_comments",
				"tickets.ticket_attachments", "knowledge.knowledge_documents",
				"knowledge.knowledge_chunks", "knowledge.indexing_jobs", "knowledge.knowledge_chunk_embeddings",
				"assistant.conversations", "assistant.conversation_turns")),
				tables.toString());
		assertEquals(0, foreignOwned);
		for (var table : tables) {
			assertFalse(jdbcTemplate.queryForObject("SELECT has_table_privilege(?, 'TRUNCATE')", Boolean.class, table),
					"Application role can truncate " + table);
		}
	}

	/**
	 * Every tenant table enforces RLS. The RBAC catalog (V5) is global and read-only for the
	 * application role (see RbacCatalogIntegrationTests). The indexing queue (V9, ADR-0010) holds
	 * identifiers only and is how the background indexer finds its organization; its columns are
	 * checked in KnowledgeSchemaIntegrationTests. Those are the only exceptions.
	 */
	@Test
	void everyTenantTableEnforcesRowLevelSecurity() {
		var unprotected = jdbcTemplate.queryForList("""
				SELECT format('%I.%I', n.nspname, c.relname) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
				WHERE n.nspname IN ('organizations', 'tickets', 'knowledge', 'assistant') AND c.relkind = 'r'
				  AND NOT (n.nspname = 'organizations'
				           AND c.relname IN ('roles', 'permissions', 'role_permissions', 'platform_user_roles'))
				  AND NOT (n.nspname = 'knowledge' AND c.relname = 'indexing_jobs')
				  AND NOT (c.relrowsecurity AND c.relforcerowsecurity)""", String.class);

		assertEquals(List.of(), unprotected);
	}

	/**
	 * pgvector 0.8.7 (ADR-0011, VD-047) is not a trusted extension: the bootstrap superuser
	 * creates it (docker/postgres/initdb/20-create-extensions.sh), never the owner role.
	 */
	@Test
	void pgvectorIsInstalledBySuperuser() {
		var extension = jdbcTemplate.queryForMap("""
				SELECT e.extversion, r.rolsuper FROM pg_extension e JOIN pg_roles r ON r.oid = e.extowner
				WHERE e.extname = 'vector'""");

		assertEquals("0.8.7", extension.get("extversion"));
		assertTrue((Boolean) extension.get("rolsuper"));
		assertEquals(17, jdbcTemplate.queryForObject("SELECT current_setting('server_version_num')::int / 10000",
				Integer.class));
	}

	@Test
	void applicationRoleCannotCreateObjects() {
		for (var schema : List.of("identity", "organizations", "tickets", "knowledge", "public")) {
			var error = assertThrows(DataAccessException.class,
					() -> jdbcTemplate.execute("CREATE TABLE " + schema + ".forbidden (id integer)"));
			var cause = error.getMostSpecificCause().getMessage();
			assertTrue(cause.contains("permission denied for schema " + schema), cause);
		}
	}

	@Test
	void generatesTimeOrderedUuidVersion7() throws Exception {
		var before = Instant.now().minus(Duration.ofMinutes(1));
		var first = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
		jdbcTemplate.execute("SELECT pg_sleep(0.005)");
		var second = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
		var after = Instant.now().plus(Duration.ofMinutes(1));

		for (var uuid : List.of(first, second)) {
			assertEquals(7, uuid.version());
			assertEquals(2, uuid.variant());
			var timestamp = Instant.ofEpochMilli(uuid.getMostSignificantBits() >>> 16);
			assertTrue(timestamp.isAfter(before) && timestamp.isBefore(after), "Unexpected timestamp " + timestamp);
		}
		assertTrue(first.toString().compareTo(second.toString()) < 0, "UUIDs must sort by creation time");
	}
}
