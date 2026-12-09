package com.vernudesk.organizations.internal;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.vernudesk.TestDatabase;
import com.vernudesk.identity.CurrentAccount;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/** The user context (ADR-0004) is bound only from the authenticated account and per transaction. */
@SpringBootTest
class UserDatabaseContextIntegrationTests {

	private static final String CURRENT_USER = "SELECT public.current_user_id()";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@MockitoBean
	private CurrentAccount currentAccount;

	@Autowired
	private UserDatabaseContext userContext;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Test
	void bindsTheAuthenticatedAccountForTheCurrentTransactionOnly() {
		var userId = UUID.randomUUID();
		when(currentAccount.userId()).thenReturn(Optional.of(userId));

		var boundInsideTransaction = transactionTemplate.execute(status -> {
			assertEquals(userId, userContext.bindAuthenticatedUser());
			return jdbcTemplate.queryForObject(CURRENT_USER, UUID.class);
		});

		assertEquals(userId, boundInsideTransaction);
		assertNull(transactionTemplate.execute(status -> jdbcTemplate.queryForObject(CURRENT_USER, UUID.class)));
	}

	@Test
	void anonymousRequestsBindNothing() {
		when(currentAccount.userId()).thenReturn(Optional.empty());

		var boundAfterFailure = transactionTemplate.execute(status -> {
			assertThrows(AuthenticationCredentialsNotFoundException.class, userContext::bindAuthenticatedUser);
			return jdbcTemplate.queryForObject(CURRENT_USER, UUID.class);
		});

		assertNull(boundAfterFailure);
	}

	@Test
	void requiresAnActiveTransaction() {
		when(currentAccount.userId()).thenReturn(Optional.of(UUID.randomUUID()));

		assertThrows(IllegalStateException.class, userContext::bindAuthenticatedUser);
	}
}
