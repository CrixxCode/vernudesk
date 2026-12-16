package com.vernudesk.identity;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Public profile data of global accounts for other modules (VD-S1-07).
 *
 * <p>It only returns what may be shown to other members of an organization. Callers decide who
 * may see it: this contract does no authorization and must only be used after the caller has
 * checked access to the organization the accounts belong to.
 */
public interface AccountDirectory {

	/** Display names of the given accounts, by id; unknown ids are left out. */
	Map<UUID, String> displayNames(Collection<UUID> userIds);

	/** The id of the account with this email address (normalized here), if there is one. */
	Optional<UUID> findIdByEmail(String email);
}
