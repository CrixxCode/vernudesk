package com.vernudesk.identity.internal;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.vernudesk.identity.EmailAddresses;

/** Global identity of a person (VD-010). Not owned by any organization. */
@Entity
@Table(schema = "identity", name = "users")
class User {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "email_normalized", nullable = false, length = 320)
	private String emailNormalized;

	@Column(name = "display_name", nullable = false, length = 200)
	private String displayName;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private UserStatus status;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected User() {
		// For JPA.
	}

	User(String email, String displayName) {
		this.emailNormalized = EmailAddresses.normalize(email);
		this.displayName = displayName == null ? null : displayName.strip();
		this.status = UserStatus.ACTIVE;
	}

	UUID getId() {
		return id;
	}

	String getEmailNormalized() {
		return emailNormalized;
	}

	String getDisplayName() {
		return displayName;
	}

	boolean isActive() {
		return status == UserStatus.ACTIVE;
	}
}
