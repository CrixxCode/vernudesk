package com.vernudesk.organizations.internal;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;
import com.vernudesk.organizations.BackgroundOrganizationContext;
import com.vernudesk.organizations.OrganizationNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** {@link BackgroundOrganizationContext} (ADR-0010): only an existing, active organization is bound. */
@SpringBootTest
class BackgroundOrganizationContextIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private BackgroundOrganizationContext context;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Test
	void anActiveOrganizationIsBoundForTheTransactionOnly() {
		var alpha = createOrganization("ACTIVE");

		Integer visible = transactionTemplate.execute(transaction -> {
			context.bind(alpha);
			return jdbcTemplate.queryForObject("SELECT count(*) FROM organizations.organizations WHERE id = ?",
					Integer.class, alpha);
		});

		Integer afterwards = transactionTemplate.execute(transaction -> jdbcTemplate.queryForObject(
				"SELECT count(*) FROM organizations.organizations WHERE id = ?", Integer.class, alpha));
		assertEquals(1, visible);
		assertEquals(0, afterwards, "the context ended with its transaction");
	}

	@Test
	void aMissingOrInactiveOrganizationIsRefused() {
		var suspended = createOrganization("SUSPENDED");

		assertThrows(OrganizationNotFoundException.class,
				() -> transactionTemplate.executeWithoutResult(transaction -> context.bind(UUID.randomUUID())));
		assertThrows(OrganizationNotFoundException.class,
				() -> transactionTemplate.executeWithoutResult(transaction -> context.bind(suspended)));
	}

	@Test
	void itRequiresATransaction() {
		assertThrows(IllegalStateException.class, () -> context.bind(createOrganization("ACTIVE")));
	}

	private UUID createOrganization(String status) {
		return transactionTemplate.execute(transaction -> {
			var id = jdbcTemplate.queryForObject("SELECT public.uuid_generate_v7()", UUID.class);
			jdbcTemplate.queryForObject("SELECT set_config('app.current_organization_id', ?, true)", String.class,
					id.toString());
			jdbcTemplate.update("INSERT INTO organizations.organizations (id, slug, name, status) VALUES (?, ?, ?, ?)",
					id, "org-" + UUID.randomUUID(), "Organization", status);
			return id;
		});
	}
}
