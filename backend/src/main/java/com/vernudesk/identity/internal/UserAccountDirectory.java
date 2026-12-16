package com.vernudesk.identity.internal;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.AccountDirectory;
import com.vernudesk.identity.EmailAddresses;

/** {@link AccountDirectory} over {@code identity.users}, a global table without RLS. */
@Component
class UserAccountDirectory implements AccountDirectory {

	private final UserRepository users;

	UserAccountDirectory(UserRepository users) {
		this.users = users;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, String> displayNames(Collection<UUID> userIds) {
		if (userIds.isEmpty()) {
			return Map.of();
		}
		return users.findAllById(userIds).stream().collect(Collectors.toMap(User::getId, User::getDisplayName));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UUID> findIdByEmail(String email) {
		return users.findByEmailNormalized(EmailAddresses.normalize(email)).map(User::getId);
	}
}
