package com.vernudesk.organizations.internal;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.vernudesk.identity.CurrentAccount;

/**
 * Binds the authenticated account to the current database transaction (ADR-0004).
 *
 * <p>{@code public.current_user_id()} reads the transaction-local setting written here. It only
 * enables reads: the account's own memberships and the organizations where one of them is active.
 * Writes still require the organization context. The account always comes from the session
 * ({@link CurrentAccount}), never from the request, and the setting disappears with the
 * transaction, so it never leaks to the next user of a pooled connection.
 */
@Component
class UserDatabaseContext {

	static final String SETTING = "app.current_user_id";

	private final JdbcTemplate jdbcTemplate;
	private final CurrentAccount currentAccount;

	UserDatabaseContext(JdbcTemplate jdbcTemplate, CurrentAccount currentAccount) {
		this.jdbcTemplate = jdbcTemplate;
		this.currentAccount = currentAccount;
	}

	/**
	 * Binds the authenticated account to the current transaction.
	 *
	 * @return the id of the bound account
	 * @throws AuthenticationCredentialsNotFoundException if the request is anonymous
	 * @throws IllegalStateException if no transaction is active, because the setting would be lost
	 *         as soon as the statement finished
	 */
	UUID bindAuthenticatedUser() {
		var userId = currentAccount.userId()
			.orElseThrow(() -> new AuthenticationCredentialsNotFoundException("No authenticated account"));
		if (!TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("The user database context requires an active transaction");
		}
		jdbcTemplate.queryForObject("SELECT set_config(?, ?, true)", String.class, SETTING, userId.toString());
		return userId;
	}

	/**
	 * Removes the account from the current transaction, so that only the organization context
	 * bound afterwards decides which rows are visible ({@code public.current_user_id()} turns
	 * the empty value into {@code NULL}).
	 */
	void clear() {
		jdbcTemplate.queryForObject("SELECT set_config(?, '', true)", String.class, SETTING);
	}
}
