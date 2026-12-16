package com.vernudesk.identity;

import java.util.Locale;

/**
 * Normalization shared by every email lookup and every stored address; must match
 * {@code ck_users_email_normalized} and {@code ck_organization_invitations_email_normalized}.
 */
public final class EmailAddresses {

	private EmailAddresses() {
	}

	public static String normalize(String email) {
		return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}
}
