package com.vernudesk.organizations.internal;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.AccountDirectory;
import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationNotFoundException;
import com.vernudesk.organizations.OrganizationPermission;
import com.vernudesk.organizations.internal.AccountOrganizations.AccountOrganization;

/**
 * Reads one organization and its members (VD-S1-07). Every method checks access first with
 * {@link OrganizationAccess}, which also binds the organization's RLS context; queries still
 * filter by the organization explicitly.
 */
@Service
class OrganizationQueries {

	private final OrganizationAccess access;
	private final OrganizationRepository organizations;
	private final OrganizationMembershipRepository memberships;
	private final AccountDirectory accounts;

	OrganizationQueries(OrganizationAccess access, OrganizationRepository organizations,
			OrganizationMembershipRepository memberships, AccountDirectory accounts) {
		this.access = access;
		this.organizations = organizations;
		this.memberships = memberships;
		this.accounts = accounts;
	}

	/** The organization with the role of the signed-in account in it ({@code organization:read}). */
	@Transactional(readOnly = true)
	public AccountOrganization read(UUID organizationId) {
		var member = access.require(organizationId, OrganizationPermission.ORGANIZATION_READ);
		var organization = organizations.findById(organizationId).orElseThrow(OrganizationNotFoundException::new);
		return new AccountOrganization(organization.getId(), organization.getSlug(), organization.getName(),
				MembershipRole.valueOf(member.role()));
	}

	/**
	 * Active members of the organization, sorted by display name ({@code members:read}).
	 *
	 * <p>Provisional rule (VD-S1-07): disabled memberships are left out until member management
	 * ({@code members:manage}) needs them.
	 */
	@Transactional(readOnly = true)
	public List<Member> members(UUID organizationId) {
		access.require(organizationId, OrganizationPermission.MEMBERS_READ);
		var active = memberships.findByOrganizationIdAndStatus(organizationId, MembershipStatus.ACTIVE);
		var displayNames = accounts
			.displayNames(active.stream().map(OrganizationMembership::getUserId).toList());
		return active.stream()
			.map(membership -> new Member(membership.getId(), membership.getUserId(),
					displayNames.get(membership.getUserId()), membership.getRole()))
			.sorted(Comparator.comparing(Member::displayName, Comparator.nullsLast(Comparator.naturalOrder()))
				.thenComparing(Member::userId))
			.toList();
	}

	/**
	 * A member as other members see it: no email or other personal data. The membership id is what
	 * tickets reference, for example to assign one (VD-S2-06).
	 */
	record Member(UUID membershipId, UUID userId, String displayName, MembershipRole role) {
	}
}
