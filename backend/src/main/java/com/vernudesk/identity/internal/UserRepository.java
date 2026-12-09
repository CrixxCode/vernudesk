package com.vernudesk.identity.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface UserRepository extends JpaRepository<User, UUID> {

	/** Expects an address already normalized with {@link EmailAddresses#normalize(String)}. */
	Optional<User> findByEmailNormalized(String emailNormalized);
}
