package com.vernudesk.identity.internal;

import java.io.Serial;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Authenticated account kept in the HTTP session. It carries no authorities: organization roles
 * and permissions are resolved per request in the organization being accessed (VD-S1-07), never
 * stored globally (VD-010, VD-023).
 */
final class AccountPrincipal implements UserDetails, CredentialsContainer {

	@Serial
	private static final long serialVersionUID = 1L;

	private final UUID userId;
	private final String email;
	private final String displayName;
	private String passwordHash;

	AccountPrincipal(UUID userId, String email, String displayName, String passwordHash) {
		this.userId = userId;
		this.email = email;
		this.displayName = displayName;
		this.passwordHash = passwordHash;
	}

	UUID userId() {
		return userId;
	}

	String email() {
		return email;
	}

	String displayName() {
		return displayName;
	}

	@Override
	public String getUsername() {
		return email;
	}

	@Override
	public String getPassword() {
		return passwordHash;
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of();
	}

	@Override
	public void eraseCredentials() {
		this.passwordHash = null;
	}
}
