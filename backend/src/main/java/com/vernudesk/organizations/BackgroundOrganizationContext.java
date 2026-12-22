package com.vernudesk.organizations;

import java.util.UUID;

/**
 * Binds an organization's row-level security context for work that runs in the background,
 * without a signed-in account (ADR-0010, VD-046). It is the third exception to the rule that the
 * context is only bound after checking a membership (AGENTS.md section 6), after ADR-0007 and
 * ADR-0008.
 *
 * <p>Only background jobs may use it, and only for an organization read from a row that the
 * backend itself wrote under that organization's context, such as a queued indexing job; never
 * for an id that comes from an HTTP request. It grants no permission: there is no account, and
 * the job decides on its own what it may do. No controller may depend on it, which
 * {@code ApplicationModulesTests} checks.
 */
public interface BackgroundOrganizationContext {

	/**
	 * Binds the organization to the current transaction if it exists and is active.
	 *
	 * @throws IllegalStateException if no transaction is active
	 * @throws OrganizationNotFoundException if the organization does not exist or is not active;
	 *         the transaction must not go on with the context bound
	 */
	void bind(UUID organizationId);
}
