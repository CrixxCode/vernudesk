package com.vernudesk.identity;

import java.util.UUID;

/**
 * Creates global accounts with a password (VD-011). There is no public sign-up: the only caller
 * is the acceptance of an organization invitation (VD-S1-08), which must have checked the
 * invitation first. Runs in the caller's transaction, so the account disappears if the
 * acceptance fails.
 */
public interface AccountRegistration {

	/** Shortest accepted password, in characters (provisional policy, VD-037). */
	int MIN_PASSWORD_LENGTH = 12;

	/** Bcrypt only uses the first 72 bytes and Spring Security rejects longer passwords. */
	int MAX_PASSWORD_BYTES = 72;

	/**
	 * Creates an active account and its password credential (stored only as a hash).
	 *
	 * @return the id of the new account
	 * @throws InvalidAccountDetailsException if the display name is blank or too long, or the
	 *         password does not meet the policy
	 * @throws AccountAlreadyExistsException if an account already uses the email address
	 */
	UUID register(String email, String displayName, String rawPassword);
}
