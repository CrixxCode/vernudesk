package com.vernudesk.organizations.internal;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationAccessDeniedException;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationNotFoundException;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * {@link OrganizationAccess} with one query per request (ADR-0006 section 5): the active
 * membership of the session's account, the active organization and the permissions of the
 * membership's role, read from the RBAC catalog.
 *
 * <p>The query runs under the user context (ADR-0004), which only lets the account read its
 * own memberships and the organizations where one of them is active, and it also filters by
 * account explicitly. Only after a successful check is the user context cleared and the
 * organization context bound, so that the rest of the transaction sees that organization only.
 */
@Component
class DatabaseOrganizationAccess implements OrganizationAccess {

	private static final String MEMBERSHIP_QUERY = """
			SELECT m.id AS membership_id, m.role, p.code AS permission
			FROM organizations.organization_memberships m
			JOIN organizations.organizations o ON o.id = m.organization_id
			JOIN organizations.roles r ON r.scope = m.role_scope AND r.code = m.role
			LEFT JOIN organizations.role_permissions rp ON rp.role_id = r.id
			LEFT JOIN organizations.permissions p ON p.id = rp.permission_id AND p.scope = 'ORGANIZATION'
			WHERE m.user_id = ?
			  AND m.organization_id = ?
			  AND m.status = 'ACTIVE'
			  AND o.status = 'ACTIVE'
			""";

	private static final Map<String, OrganizationPermission> PERMISSIONS_BY_CODE = Arrays
		.stream(OrganizationPermission.values())
		.collect(Collectors.toUnmodifiableMap(OrganizationPermission::code, Function.identity()));

	private final JdbcTemplate jdbcTemplate;
	private final UserDatabaseContext userContext;
	private final OrganizationDatabaseContext organizationContext;

	DatabaseOrganizationAccess(JdbcTemplate jdbcTemplate, UserDatabaseContext userContext,
			OrganizationDatabaseContext organizationContext) {
		this.jdbcTemplate = jdbcTemplate;
		this.userContext = userContext;
		this.organizationContext = organizationContext;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public OrganizationMember require(UUID organizationId, OrganizationPermission permission) {
		Objects.requireNonNull(permission, "permission must not be null");
		return check(organizationId, EnumSet.of(permission));
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public OrganizationMember requireAny(UUID organizationId, OrganizationPermission permission,
			OrganizationPermission... others) {
		Objects.requireNonNull(permission, "permission must not be null");
		Objects.requireNonNull(others, "others must not be null");
		return check(organizationId, EnumSet.of(permission, others));
	}

	/** Grants access if the member's role has at least one of the accepted permissions. */
	private OrganizationMember check(UUID organizationId, Set<OrganizationPermission> accepted) {
		Objects.requireNonNull(organizationId, "organizationId must not be null");
		var userId = userContext.bindAuthenticatedUser();

		List<GrantRow> rows = jdbcTemplate.query(MEMBERSHIP_QUERY,
				(resultSet, rowNumber) -> new GrantRow(resultSet.getObject("membership_id", UUID.class),
						resultSet.getString("role"), resultSet.getString("permission")),
				userId, organizationId);
		if (rows.isEmpty()) {
			throw new OrganizationNotFoundException();
		}

		// Codes unknown to this version of the code are ignored: they grant nothing.
		var permissions = EnumSet.noneOf(OrganizationPermission.class);
		rows.stream()
			.map(GrantRow::permission)
			.filter(Objects::nonNull)
			.map(PERMISSIONS_BY_CODE::get)
			.filter(Objects::nonNull)
			.forEach(permissions::add);
		if (accepted.stream().noneMatch(permissions::contains)) {
			throw new OrganizationAccessDeniedException();
		}

		userContext.clear();
		organizationContext.bind(organizationId);
		var membership = rows.getFirst();
		return new OrganizationMember(membership.membershipId(), userId, organizationId, membership.role(), permissions);
	}

	private record GrantRow(UUID membershipId, String role, String permission) {
	}
}
