package com.vernudesk.organizations.internal;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Organizations of the authenticated account and its role in each one (VD-S1-06).
 *
 * <p>Each role belongs to its own organization: nothing is merged or carried over between them
 * (VD-010). Queries filter by the session's account explicitly; the user context bound for RLS
 * (ADR-0004) is defence in depth, not a substitute.
 *
 * <p>Provisional rule (VD-S1-06): only active memberships in {@code ACTIVE} organizations are
 * listed. Pending, suspended, archived or pending-deletion organizations are left out until
 * their access rules are decided.
 */
@Service
class AccountOrganizations {

	private final UserDatabaseContext userContext;
	private final OrganizationMembershipRepository memberships;
	private final OrganizationRepository organizations;

	AccountOrganizations(UserDatabaseContext userContext, OrganizationMembershipRepository memberships,
			OrganizationRepository organizations) {
		this.userContext = userContext;
		this.memberships = memberships;
		this.organizations = organizations;
	}

	@Transactional(readOnly = true)
	public List<AccountOrganization> listForAuthenticatedAccount() {
		var userId = userContext.bindAuthenticatedUser();
		Map<UUID, MembershipRole> roles = memberships.findByUserIdAndStatus(userId, MembershipStatus.ACTIVE)
			.stream()
			.collect(Collectors.toMap(OrganizationMembership::getOrganizationId, OrganizationMembership::getRole));
		if (roles.isEmpty()) {
			return List.of();
		}
		return organizations.findByIdInAndStatus(roles.keySet(), OrganizationStatus.ACTIVE)
			.stream()
			.map(organization -> new AccountOrganization(organization.getId(), organization.getSlug(),
					organization.getName(), roles.get(organization.getId())))
			.sorted(Comparator.comparing(AccountOrganization::name).thenComparing(AccountOrganization::slug))
			.toList();
	}

	/** One organization of the account, with the role the account has in that organization only. */
	record AccountOrganization(UUID id, String slug, String name, MembershipRole role) {
	}
}
