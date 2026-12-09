package com.vernudesk.identity;

import java.util.Optional;
import java.util.UUID;

/**
 * The account authenticated in the current request (VD-S1-05, ADR-0005).
 *
 * <p>Other modules use it to scope their queries to the signed-in account. They must never trust
 * an account id sent by the client. The account carries no roles: organization roles are resolved
 * in the organization being accessed (VD-010).
 */
public interface CurrentAccount {

	/** The id of the authenticated account, or empty when the request is anonymous. */
	Optional<UUID> userId();
}
