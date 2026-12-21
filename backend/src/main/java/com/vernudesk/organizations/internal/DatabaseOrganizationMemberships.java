package com.vernudesk.organizations.internal;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.AccountDirectory;
import com.vernudesk.organizations.ActiveMembership;
import com.vernudesk.organizations.OrganizationMemberships;

/**
 * {@link OrganizationMemberships} over the membership repository and the account directory. Row-level security limits the
 * query to the organization bound by {@code OrganizationAccess.require}; the query also filters by
 * organization explicitly.
 */
@Component
class DatabaseOrganizationMemberships implements OrganizationMemberships {

	private final OrganizationMembershipRepository memberships;
	private final AccountDirectory accounts;

	DatabaseOrganizationMemberships(OrganizationMembershipRepository memberships, AccountDirectory accounts) {
		this.memberships = memberships;
		this.accounts = accounts;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<ActiveMembership> findActive(UUID organizationId, UUID membershipId) {
		Objects.requireNonNull(organizationId, "organizationId must not be null");
		Objects.requireNonNull(membershipId, "membershipId must not be null");
		return memberships.findByOrganizationIdAndId(organizationId, membershipId)
			.filter(membership -> membership.getStatus() == MembershipStatus.ACTIVE)
			.map(membership -> new ActiveMembership(membership.getId(), membership.getUserId(),
					membership.getOrganizationId(), membership.getRole().name()));
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Map<UUID, String> displayNames(UUID organizationId, Collection<UUID> membershipIds) {
		Objects.requireNonNull(organizationId, "organizationId must not be null");
		var ids = membershipIds.stream().filter(Objects::nonNull).distinct().toList();
		if (ids.isEmpty()) {
			return Map.of();
		}
		var found = memberships.findByOrganizationIdAndIdIn(organizationId, ids);
		var names = accounts.displayNames(found.stream().map(OrganizationMembership::getUserId).toList());
		var byMembership = new HashMap<UUID, String>();
		found.forEach(membership -> {
			var name = names.get(membership.getUserId());
			if (name != null) {
				byMembership.put(membership.getId(), name);
			}
		});
		return Map.copyOf(byMembership);
	}
}
