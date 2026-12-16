package com.vernudesk.organizations.internal;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Invitation tokens (VD-011, VD-037): 32 random bytes from {@link SecureRandom}, shown once as
 * unpadded base64url (43 characters). Only their SHA-256 hash is stored
 * ({@code ck_organization_invitations_token_hash} expects 32 bytes), so a database leak does
 * not reveal usable tokens.
 */
@Component
class InvitationTokens {

	private static final int TOKEN_BYTES = 32;
	private static final Pattern TOKEN_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");

	private final SecureRandom random = new SecureRandom();

	IssuedToken issue() {
		var secret = new byte[TOKEN_BYTES];
		random.nextBytes(secret);
		return new IssuedToken(Base64.getUrlEncoder().withoutPadding().encodeToString(secret), sha256(secret));
	}

	/** Hash of a token received from a client; empty when it cannot be a token issued here. */
	Optional<byte[]> hashOf(String token) {
		if (token == null || !TOKEN_FORMAT.matcher(token).matches()) {
			return Optional.empty();
		}
		return Optional.of(sha256(Base64.getUrlDecoder().decode(token)));
	}

	private static byte[] sha256(byte[] secret) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(secret);
		}
		catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException("SHA-256 is required by every Java platform", impossible);
		}
	}

	/** A new token: {@code value} goes to the inviter once; {@code hash} goes to the database. */
	record IssuedToken(String value, byte[] hash) {
	}
}
