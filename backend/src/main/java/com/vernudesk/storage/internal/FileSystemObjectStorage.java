package com.vernudesk.storage.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.vernudesk.storage.ObjectStorage;
import com.vernudesk.storage.StorageException;

/**
 * {@link ObjectStorage} on the local file system (ADR-0009, option A). Each object is a file at
 * {@code {root}/{organizationId}/{uuid}}. An S3-compatible implementation will replace it when the
 * hosting is chosen (P-9).
 *
 * <p>Keys are validated against a strict pattern and the resolved path must stay under the root,
 * so no key can reach another directory (path traversal). Files are written to a temporary name
 * and then moved, so a reader never sees a half-written object.
 */
@Component
class FileSystemObjectStorage implements ObjectStorage {

	private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
	private static final Pattern KEY = Pattern.compile(UUID_PATTERN + "/" + UUID_PATTERN);

	private final SecureRandom random = new SecureRandom();
	private final Path root;

	FileSystemObjectStorage(@Value("${vernudesk.storage.root}") Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	@Override
	public String newKey(UUID organizationId) {
		Objects.requireNonNull(organizationId, "organizationId must not be null");
		return organizationId + "/" + uuidVersion7();
	}

	@Override
	public void put(String key, byte[] content) {
		Objects.requireNonNull(content, "content must not be null");
		var target = resolve(key);
		try {
			Files.createDirectories(target.getParent());
			var temporary = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
			try {
				Files.write(temporary, content);
				Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
			}
			finally {
				Files.deleteIfExists(temporary);
			}
		}
		catch (IOException ex) {
			throw new StorageException("Could not store object " + key, ex);
		}
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status != STATUS_COMMITTED) {
						deleteQuietly(target);
					}
				}
			});
		}
	}

	@Override
	public InputStream open(String key) {
		try {
			return Files.newInputStream(resolve(key));
		}
		catch (IOException ex) {
			throw new StorageException("Could not open object " + key, ex);
		}
	}

	@Override
	public void delete(String key) {
		var target = resolve(key);
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status == STATUS_COMMITTED) {
						deleteQuietly(target);
					}
				}
			});
			return;
		}
		try {
			Files.deleteIfExists(target);
		}
		catch (IOException ex) {
			throw new StorageException("Could not delete object " + key, ex);
		}
	}

	private Path resolve(String key) {
		if (key == null || !KEY.matcher(key).matches()) {
			throw new IllegalArgumentException("Invalid object key");
		}
		var path = root.resolve(key).normalize();
		if (!path.startsWith(root)) {
			throw new IllegalArgumentException("Invalid object key");
		}
		return path;
	}

	private static void deleteQuietly(Path path) {
		try {
			Files.deleteIfExists(path);
		}
		catch (IOException ex) {
			// An orphan file grants no access; a later reconciliation can remove it (ADR-0009).
		}
	}

	/** RFC 9562 version 7: 48-bit Unix time in milliseconds, then random bits. */
	private UUID uuidVersion7() {
		var bytes = new byte[16];
		random.nextBytes(bytes);
		var millis = System.currentTimeMillis();
		for (int i = 0; i < 6; i++) {
			bytes[i] = (byte) (millis >>> (40 - 8 * i));
		}
		bytes[6] = (byte) ((bytes[6] & 0x0f) | 0x70);
		bytes[8] = (byte) ((bytes[8] & 0x3f) | 0x80);
		long most = 0;
		long least = 0;
		for (int i = 0; i < 8; i++) {
			most = (most << 8) | (bytes[i] & 0xff);
			least = (least << 8) | (bytes[8 + i] & 0xff);
		}
		return new UUID(most, least);
	}
}
