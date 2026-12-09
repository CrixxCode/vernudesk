package com.vernudesk.identity.internal;

import java.util.Locale;

/** Normalization shared by every email lookup; must match {@code ck_users_email_normalized}. */
final class EmailAddresses {

	private EmailAddresses() {
	}

	static String normalize(String email) {
		return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}
}
