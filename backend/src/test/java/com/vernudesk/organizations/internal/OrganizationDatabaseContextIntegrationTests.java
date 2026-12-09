package com.vernudesk.organizations.internal;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Row-level security with the transaction-scoped organization context (VD-S1-01).
 *
 * <p>The probe table only exists during this test class and follows the pattern every tenant
 * table must use: {@code ENABLE} and {@code FORCE ROW LEVEL SECURITY} plus a policy on
 * {@code public.current_organization_id()}. All checks run as the application role.
 */
@SpringBootTest
class OrganizationDatabaseContextIntegrationTests {

	private static final UUID ORGANIZATION_A = UUID.randomUUID();
	private static final UUID ORGANIZATION_B = UUID.randomUUID();

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private OrganizationDatabaseContext organizationContext;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@BeforeAll
	static void createProbeTable(@Autowired OrganizationDatabaseContext context, @Autowired JdbcTemplate jdbc,
			@Autowired TransactionTemplate transactions) throws SQLException {
		// Resolving these parameters starts the Spring context, so Flyway has already created the
		// schema and its default privileges for the application role.
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.execute("""
					CREATE TABLE organizations.rls_probe (
					    id uuid PRIMARY KEY DEFAULT public.uuid_generate_v7(),
					    organization_id uuid NOT NULL,
					    label text NOT NULL
					)""");
			statement.execute("ALTER TABLE organizations.rls_probe ENABLE ROW LEVEL SECURITY");
			statement.execute("ALTER TABLE organizations.rls_probe FORCE ROW LEVEL SECURITY");
			statement.execute("""
					CREATE POLICY rls_probe_isolation ON organizations.rls_probe
					    USING (organization_id = public.current_organization_id())
					    WITH CHECK (organization_id = public.current_organization_id())""");
		}
		// Rows are inserted as the application role, which also exercises the WITH CHECK clause.
		insertProbeRow(context, jdbc, transactions, ORGANIZATION_A, "row-a");
		insertProbeRow(context, jdbc, transactions, ORGANIZATION_B, "row-b");
	}

	private static void insertProbeRow(OrganizationDatabaseContext context, JdbcTemplate jdbc,
			TransactionTemplate transactions, UUID organizationId, String label) {
		transactions.executeWithoutResult(status -> {
			context.bind(organizationId);
			jdbc.update("INSERT INTO organizations.rls_probe (organization_id, label) VALUES (?, ?)", organizationId,
					label);
		});
	}

	@AfterAll
	static void dropProbeTable() throws SQLException {
		try (var owner = TestDatabase.ownerConnection(); var statement = owner.createStatement()) {
			statement.execute("DROP TABLE IF EXISTS organizations.rls_probe");
		}
	}

	@Test
	void readsOnlyRowsOfBoundOrganization() {
		var labels = transactionTemplate.execute(status -> {
			organizationContext.bind(ORGANIZATION_A);
			return jdbcTemplate.queryForList("SELECT label FROM organizations.rls_probe", String.class);
		});

		assertEquals(List.of("row-a"), labels);
	}

	@Test
	void returnsNoRowsWithoutContext() {
		var outsideTransaction = countProbeRows();
		var insideTransactionWithoutBinding = transactionTemplate.execute(status -> countProbeRows());

		assertEquals(0, outsideTransaction);
		assertEquals(0, insideTransactionWithoutBinding);
	}

	@Test
	void rejectsInsertForAnotherOrganization() {
		var error = assertThrows(DataAccessException.class, () -> transactionTemplate.executeWithoutResult(status -> {
			organizationContext.bind(ORGANIZATION_A);
			jdbcTemplate.update("INSERT INTO organizations.rls_probe (organization_id, label) VALUES (?, 'intruder')",
					ORGANIZATION_B);
		}));

		var cause = error.getMostSpecificCause().getMessage();
		assertTrue(cause.contains("new row violates row-level security policy"), cause);
	}

	@Test
	void cannotUpdateOrDeleteRowsOfAnotherOrganization() {
		var affected = transactionTemplate.execute(status -> {
			organizationContext.bind(ORGANIZATION_A);
			var updated = jdbcTemplate.update("UPDATE organizations.rls_probe SET label = 'changed' WHERE organization_id = ?",
					ORGANIZATION_B);
			var deleted = jdbcTemplate.update("DELETE FROM organizations.rls_probe WHERE organization_id = ?",
					ORGANIZATION_B);
			return updated + deleted;
		});

		assertEquals(0, affected);
		var labelB = transactionTemplate.execute(status -> {
			organizationContext.bind(ORGANIZATION_B);
			return jdbcTemplate.queryForObject("SELECT label FROM organizations.rls_probe", String.class);
		});
		assertEquals("row-b", labelB);
	}

	@Test
	void contextDoesNotOutliveItsTransactionOnTheSameConnection() throws SQLException {
		try (var connection = TestDatabase.appConnection()) {
			connection.setAutoCommit(false);
			try (var statement = connection.prepareStatement("SELECT set_config(?, ?, true)")) {
				statement.setString(1, OrganizationDatabaseContext.SETTING);
				statement.setString(2, ORGANIZATION_A.toString());
				statement.execute();
			}
			assertEquals(1, countRows(connection));
			connection.commit();

			assertEquals(0, countRows(connection));
			try (var statement = connection.createStatement();
					var result = statement.executeQuery("SELECT public.current_organization_id()")) {
				result.next();
				assertEquals(null, result.getObject(1));
			}
			connection.rollback();
		}
	}

	@Test
	void bindingRequiresActiveTransaction() {
		assertThrows(IllegalStateException.class, () -> organizationContext.bind(ORGANIZATION_A));
	}

	@Test
	void forcedRowLevelSecurityAlsoAppliesToOwnerRole() throws SQLException {
		try (var owner = TestDatabase.ownerConnection()) {
			assertEquals(0, countRows(owner));
		}
	}

	private int countProbeRows() {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM organizations.rls_probe", Integer.class);
	}

	private static int countRows(java.sql.Connection connection) throws SQLException {
		try (var statement = connection.createStatement();
				var result = statement.executeQuery("SELECT count(*) FROM organizations.rls_probe")) {
			result.next();
			return result.getInt(1);
		}
	}
}
