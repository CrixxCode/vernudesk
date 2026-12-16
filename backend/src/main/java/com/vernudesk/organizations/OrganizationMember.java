package com.vernudesk.organizations;

import java.util.Set;
import java.util.UUID;

/**
 * The signed-in account as a member of one organization, returned by
 * {@link OrganizationAccess#require}. Role and permissions apply to this organization only
 * (VD-010).
 *
 * @param membershipId id of the membership that grants the role
 * @param role code of the organization role: {@code OWNER}, {@code ADMIN}, {@code AGENT} or
 *        {@code CUSTOMER}
 */
public record OrganizationMember(UUID membershipId, UUID userId, UUID organizationId, String role,
		Set<OrganizationPermission> permissions) {

	public OrganizationMember {
		permissions = Set.copyOf(permissions);
	}

	public boolean has(OrganizationPermission permission) {
		return permissions.contains(permission);
	}
}
