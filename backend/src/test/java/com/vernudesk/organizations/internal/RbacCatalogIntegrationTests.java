package com.vernudesk.organizations.internal;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.vernudesk.TestDatabase;
import com.vernudesk.organizations.OrganizationPermission;
import com.vernudesk.organizations.PlatformPermission;

import static com.vernudesk.organizations.OrganizationPermission.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RBAC catalog of {@code V5__rbac_catalog.sql} (VD-S1-03, VD-036, ADR-0006): the seeded matrix
 * matches matrix v1 and the Java constants, scopes cannot be mixed and the application role can
 * only read the catalog.
 */
@SpringBootTest
class RbacCatalogIntegrationTests {

	/** Matrix v1 (ADR-0006). Changing it requires a new migration and a new matrix version. */
	private static final Map<String, Set<String>> ORGANIZATION_MATRIX_V1 = Map.of(
			"OWNER", codes(EnumSet.complementOf(EnumSet.of(TICKETS_READ_OWN))),
			"ADMIN", codes(EnumSet.complementOf(EnumSet.of(MEMBERS_MANAGE_ADMINS, TICKETS_READ_OWN))),
			"AGENT", codes(EnumSet.of(ORGANIZATION_READ, MEMBERS_READ, TICKETS_CREATE, TICKETS_READ_ALL, TICKETS_UPDATE,
					TICKETS_ASSIGN, TICKET_COMMENTS_CREATE_PUBLIC, TICKET_COMMENTS_INTERNAL, TICKET_ATTACHMENTS_UPLOAD,
					TICKET_ATTACHMENTS_DOWNLOAD, KNOWLEDGE_READ_SHARED, KNOWLEDGE_READ_INTERNAL, ASSISTANT_USE,
					DASHBOARD_READ)),
			"CUSTOMER", codes(EnumSet.of(ORGANIZATION_READ, TICKETS_CREATE, TICKETS_READ_OWN,
					TICKET_COMMENTS_CREATE_PUBLIC, TICKET_ATTACHMENTS_UPLOAD, TICKET_ATTACHMENTS_DOWNLOAD,
					KNOWLEDGE_READ_SHARED, ASSISTANT_USE)));

	private static final Map<String, Set<String>> PLATFORM_MATRIX_V1 = Map.of("PLATFORM_OPERATOR",
			Arrays.stream(PlatformPermission.values()).map(PlatformPermission::code).collect(Collectors.toSet()));

	private static final String[] CATALOG_TABLES = { "organizations.roles", "organizations.permissions",
			"organizations.role_permissions", "organizations.platform_user_roles" };

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	/** Connects as the application role. */
	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void seededPermissionsMatchTheJavaConstants() {
		assertEquals(codes(EnumSet.allOf(OrganizationPermission.class)), permissionCodes("ORGANIZATION"));
		assertEquals(PLATFORM_MATRIX_V1.get("PLATFORM_OPERATOR"), permissionCodes("PLATFORM"));
	}

	@Test
	void seededRolesAndGrantsMatchMatrixV1() {
		assertEquals(ORGANIZATION_MATRIX_V1, grantedPermissions("ORGANIZATION"));
		assertEquals(PLATFORM_MATRIX_V1, grantedPermissions("PLATFORM"));
	}

	@Test
	void scopesCannotBeMixed() throws SQLException {
		// A platform permission for an organization role, and an organization permission for the operator.
		assertOwnerStatementViolates("fk_role_permissions_permission", """
				INSERT INTO organizations.role_permissions (role_id, permission_id, scope)
				SELECT r.id, p.id, 'ORGANIZATION' FROM organizations.roles r, organizations.permissions p
				WHERE r.code = 'OWNER' AND p.code = 'tenants:create'""");
		assertOwnerStatementViolates("fk_role_permissions_role", """
				INSERT INTO organizations.role_permissions (role_id, permission_id, scope)
				SELECT r.id, p.id, 'ORGANIZATION' FROM organizations.roles r, organizations.permissions p
				WHERE r.code = 'PLATFORM_OPERATOR' AND p.code = 'tickets:read_all'""");
		// An organization role cannot be assigned as a platform role.
		var user = createUser();
		assertOwnerStatementViolates("fk_platform_user_roles_role", """
				INSERT INTO organizations.platform_user_roles (user_id, role_id)
				SELECT '%s', id FROM organizations.roles WHERE code = 'OWNER'""".formatted(user));
	}

	@Test
	void platformOperatorCanBeAssignedByTheOwnerRole() throws SQLException {
		var user = createUser();
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.executeUpdate("""
					INSERT INTO organizations.platform_user_roles (user_id, role_id)
					SELECT '%s', id FROM organizations.roles WHERE scope = 'PLATFORM' AND code = 'PLATFORM_OPERATOR'"""
				.formatted(user));
		}

		assertEquals(1, jdbcTemplate.queryForObject("""
				SELECT count(*) FROM organizations.platform_user_roles pur
				JOIN organizations.roles r ON r.id = pur.role_id
				WHERE pur.user_id = ? AND r.code = 'PLATFORM_OPERATOR'""", Integer.class, user));
	}

	@Test
	void applicationRoleCanOnlyReadTheCatalog() {
		for (var table : CATALOG_TABLES) {
			assertTrue(jdbcTemplate.queryForObject("SELECT has_table_privilege(?, 'SELECT')", Boolean.class, table),
					table);
			for (var privilege : new String[] { "INSERT", "UPDATE", "DELETE", "TRUNCATE" }) {
				assertEquals(false, jdbcTemplate.queryForObject("SELECT has_table_privilege(?, ?)", Boolean.class,
						table, privilege), table + " " + privilege);
			}
		}
		// The application role cannot grant itself platform privileges.
		var user = createUser();
		var error = assertThrows(DataAccessException.class, () -> jdbcTemplate.update("""
				INSERT INTO organizations.platform_user_roles (user_id, role_id)
				SELECT ?, id FROM organizations.roles WHERE code = 'PLATFORM_OPERATOR'""", user));
		assertTrue(error.getMostSpecificCause().getMessage().contains("permission denied"),
				error.getMostSpecificCause().getMessage());
	}

	// --- Helpers -----------------------------------------------------------------------------

	private Set<String> permissionCodes(String scope) {
		return new HashSet<>(jdbcTemplate.queryForList(
				"SELECT code FROM organizations.permissions WHERE scope = ?", String.class, scope));
	}

	private Map<String, Set<String>> grantedPermissions(String scope) {
		var matrix = new HashMap<String, Set<String>>();
		jdbcTemplate.query("""
				SELECT r.code AS role, p.code AS permission
				FROM organizations.roles r
				LEFT JOIN organizations.role_permissions rp ON rp.role_id = r.id
				LEFT JOIN organizations.permissions p ON p.id = rp.permission_id
				WHERE r.scope = ?""", row -> {
			var permissions = matrix.computeIfAbsent(row.getString("role"), role -> new HashSet<>());
			if (row.getString("permission") != null) {
				permissions.add(row.getString("permission"));
			}
		}, scope);
		return matrix;
	}

	private UUID createUser() {
		return jdbcTemplate.queryForObject(
				"INSERT INTO identity.users (email_normalized, display_name) VALUES (?, 'Catalog test') RETURNING id",
				UUID.class, "catalog-" + UUID.randomUUID() + "@example.com");
	}

	private static void assertOwnerStatementViolates(String constraint, String sql) throws SQLException {
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			var error = assertThrows(SQLException.class, () -> statement.executeUpdate(sql));
			assertTrue(error.getMessage().contains(constraint), error.getMessage());
		}
	}

	private static Set<String> codes(Set<OrganizationPermission> permissions) {
		return permissions.stream().map(OrganizationPermission::code).collect(Collectors.toSet());
	}
}
