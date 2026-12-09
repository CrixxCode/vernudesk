package com.vernudesk.organizations.internal;

import java.util.Objects;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sets the organization whose rows the current database transaction may access.
 *
 * <p>Row-level security policies compare {@code organization_id} with
 * {@code public.current_organization_id()}, which reads the transaction-local setting written
 * here. The setting is discarded when the transaction ends, so it never leaks to the next user
 * of a pooled connection.
 *
 * <p>This is defence in depth, not authorization: callers must verify the membership of the
 * authenticated user in the organization before binding it. The class stays internal so that
 * only the organizations module, which owns membership checks, can bind an organization.
 */
@Component
public class OrganizationDatabaseContext {

	static final String SETTING = "app.current_organization_id";

	private final JdbcTemplate jdbcTemplate;

	OrganizationDatabaseContext(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * Binds the organization to the current transaction.
	 *
	 * @throws IllegalStateException if no transaction is active, because the setting would be
	 *         lost as soon as the statement finished
	 */
	public void bind(UUID organizationId) {
		Objects.requireNonNull(organizationId, "organizationId must not be null");
		if (!TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("The organization database context requires an active transaction");
		}
		jdbcTemplate.queryForObject("SELECT set_config(?, ?, true)", String.class, SETTING, organizationId.toString());
	}
}
