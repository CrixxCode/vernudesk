package com.vernudesk.identity.internal;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Password of an account, stored only as a {@code DelegatingPasswordEncoder} hash (ADR-0005).
 * Credentials are created when an invitation is accepted (VD-S1-08); sign-in only reads them.
 */
@Entity
@Table(schema = "identity", name = "user_password_credentials")
class PasswordCredential {

	@Id
	@Column(name = "user_id")
	private UUID userId;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Column(name = "password_changed_at", nullable = false)
	private Instant passwordChangedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected PasswordCredential() {
		// For JPA.
	}

	PasswordCredential(UUID userId, String passwordHash) {
		this.userId = userId;
		this.passwordHash = passwordHash;
		this.passwordChangedAt = Instant.now();
	}

	UUID getUserId() {
		return userId;
	}

	String getPasswordHash() {
		return passwordHash;
	}
}
