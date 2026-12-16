package com.vernudesk.organizations;

import java.util.UUID;

/**
 * Authorization of every request on an organization's resources (VD-S1-07, ADR-0006 section 5).
 *
 * <p>Every module that serves organization data calls {@link #require} first, with the
 * organization taken from the request path. The account always comes from the session; the
 * check never trusts ids, roles or permissions sent by the client.
 */
public interface OrganizationAccess {

	/**
	 * Checks that the signed-in account has an active membership in the organization, that the
	 * organization is active and that the membership's role grants the permission. If so, binds
	 * the organization's row-level security context to the current transaction.
	 *
	 * <p>The permission only says which action may be attempted: the module that owns the
	 * resource still applies its domain rules (ADR-0006 section 4).
	 *
	 * @return the member, for the caller's domain rules
	 * @throws OrganizationNotFoundException if the account is not an active member of an active
	 *         organization with that id (also when the organization does not exist)
	 * @throws OrganizationAccessDeniedException if the member's role lacks the permission
	 * @throws org.springframework.transaction.IllegalTransactionStateException if no transaction
	 *         is active, because the context would be lost as soon as the check finished
	 */
	OrganizationMember require(UUID organizationId, OrganizationPermission permission);
}
