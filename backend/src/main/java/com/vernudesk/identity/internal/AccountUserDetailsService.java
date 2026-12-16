package com.vernudesk.identity.internal;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.EmailAddresses;

/**
 * Loads accounts for email and password sign-in. Disabled accounts and accounts without a
 * password are reported exactly like unknown emails, so the response and the timing (the
 * provider still runs the password encoder) do not reveal which accounts exist.
 */
@Service
class AccountUserDetailsService implements UserDetailsService {

	private final UserRepository users;
	private final PasswordCredentialRepository credentials;

	AccountUserDetailsService(UserRepository users, PasswordCredentialRepository credentials) {
		this.users = users;
		this.credentials = credentials;
	}

	@Override
	@Transactional(readOnly = true)
	public AccountPrincipal loadUserByUsername(String email) {
		var user = users.findByEmailNormalized(EmailAddresses.normalize(email))
				.filter(User::isActive)
				.orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
		var credential = credentials.findById(user.getId())
				.orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
		return new AccountPrincipal(user.getId(), user.getEmailNormalized(), user.getDisplayName(),
				credential.getPasswordHash());
	}
}
