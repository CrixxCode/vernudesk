package com.vernudesk.organizations.internal;

import java.util.Objects;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Component;

import com.vernudesk.identity.CurrentAccount;
import com.vernudesk.organizations.PlatformPermission;

/**
 * Authorization of the platform operator's actions (VD-023, VD-038, ADR-0008): the signed-in
 * account must hold a platform role whose permissions include the requested one.
 *
 * <p>The catalog and {@code platform_user_roles} have no row-level security (ADR-0006); the query
 * filters by the session's account, which never comes from the request. A platform permission
 * says nothing about organization data: it never satisfies {@code OrganizationAccess}.
 */
@Component
class PlatformAccess {

	private static final String GRANT_QUERY = """
			SELECT count(*)
			FROM organizations.platform_user_roles ur
			JOIN organizations.roles r ON r.id = ur.role_id AND r.scope = 'PLATFORM'
			JOIN organizations.role_permissions rp ON rp.role_id = r.id
			JOIN organizations.permissions p ON p.id = rp.permission_id AND p.scope = 'PLATFORM'
			WHERE ur.user_id = ?
			  AND p.code = ?
			""";

	private final JdbcTemplate jdbcTemplate;
	private final CurrentAccount currentAccount;

	PlatformAccess(JdbcTemplate jdbcTemplate, CurrentAccount currentAccount) {
		this.jdbcTemplate = jdbcTemplate;
		this.currentAccount = currentAccount;
	}

	/**
	 * @return the id of the signed-in operator
	 * @throws AuthenticationCredentialsNotFoundException if the request is anonymous
	 * @throws org.springframework.web.ErrorResponseException {@code 403} if no platform role of the
	 *         account grants the permission
	 */
	UUID require(PlatformPermission permission) {
		Objects.requireNonNull(permission, "permission must not be null");
		var userId = currentAccount.userId()
			.orElseThrow(() -> new AuthenticationCredentialsNotFoundException("No authenticated account"));
		var grants = jdbcTemplate.queryForObject(GRANT_QUERY, Long.class, userId, permission.code());
		if (grants == null || grants == 0) {
			throw PlatformProblems.permissionDenied();
		}
		return userId;
	}
}
