package com.vernudesk.organizations;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Looks up the memberships of an organization for other modules' domain rules, for example that a
 * ticket is assigned only to an active agent, administrator or owner of the ticket's organization
 * (ADR-0006 section 4, rule 3).
 *
 * <p>It does not authorize anything: call {@link OrganizationAccess#require} first, in the same
 * transaction, which checks the signed-in account and binds the organization's row-level security
 * context. Without that context the lookup finds nothing.
 */
public interface OrganizationMemberships {

	/**
	 * The membership with that id, if it belongs to the organization and is active.
	 *
	 * @throws org.springframework.transaction.IllegalTransactionStateException if no transaction
	 *         is active
	 */
	Optional<ActiveMembership> findActive(UUID organizationId, UUID membershipId);

	/**
	 * Display names of the accounts behind the given memberships of the organization, by
	 * membership id; also for disabled memberships, so that old tickets still show who wrote them.
	 * Ids of other organizations or unknown ids are left out. No email or other personal data.
	 *
	 * @throws org.springframework.transaction.IllegalTransactionStateException if no transaction
	 *         is active
	 */
	Map<UUID, String> displayNames(UUID organizationId, Collection<UUID> membershipIds);
}
