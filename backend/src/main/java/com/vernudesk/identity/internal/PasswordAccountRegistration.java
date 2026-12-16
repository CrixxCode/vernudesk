package com.vernudesk.identity.internal;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.AccountAlreadyExistsException;
import com.vernudesk.identity.AccountRegistration;
import com.vernudesk.identity.EmailAddresses;
import com.vernudesk.identity.InvalidAccountDetailsException;

/** {@link AccountRegistration} with a {@code DelegatingPasswordEncoder} hash (ADR-0005). */
@Component
class PasswordAccountRegistration implements AccountRegistration {

	private static final int MAX_DISPLAY_NAME_LENGTH = 200;

	private final UserRepository users;
	private final PasswordCredentialRepository credentials;
	private final PasswordEncoder passwordEncoder;

	PasswordAccountRegistration(UserRepository users, PasswordCredentialRepository credentials,
			PasswordEncoder passwordEncoder) {
		this.users = users;
		this.credentials = credentials;
		this.passwordEncoder = passwordEncoder;
	}

	@Override
	@Transactional
	public UUID register(String email, String displayName, String rawPassword) {
		if (displayName == null || displayName.isBlank() || displayName.strip().length() > MAX_DISPLAY_NAME_LENGTH) {
			throw new InvalidAccountDetailsException(
					"The display name is required and must have at most " + MAX_DISPLAY_NAME_LENGTH + " characters.");
		}
		if (rawPassword == null || rawPassword.codePointCount(0, rawPassword.length()) < MIN_PASSWORD_LENGTH
				|| rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new InvalidAccountDetailsException("The password must have at least " + MIN_PASSWORD_LENGTH
					+ " characters and at most " + MAX_PASSWORD_BYTES + " bytes.");
		}
		var normalized = EmailAddresses.normalize(email);
		if (users.findByEmailNormalized(normalized).isPresent()) {
			throw new AccountAlreadyExistsException();
		}
		try {
			var user = users.saveAndFlush(new User(normalized, displayName));
			credentials.saveAndFlush(new PasswordCredential(user.getId(), passwordEncoder.encode(rawPassword)));
			return user.getId();
		}
		catch (DataIntegrityViolationException concurrentRegistration) {
			// Another request created the same address between the check and the insert.
			throw new AccountAlreadyExistsException();
		}
	}
}
