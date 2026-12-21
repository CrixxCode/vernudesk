package com.vernudesk.organizations.internal;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.organizations.ActiveMembership;
import com.vernudesk.organizations.OrganizationMemberships;

/**
 * {@link OrganizationMemberships} over the membership repository. Row-level security limits the
 * query to the organization bound by {@code OrganizationAccess.require}; the query also filters by
 * organization explicitly.
 */
@Component
class DatabaseOrganizationMemberships implements OrganizationMemberships {

	private final OrganizationMembershipRepository memberships;

	DatabaseOrganizationMemberships(OrganizationMembershipRepository memberships) {
		this.memberships = memberships;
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
}
