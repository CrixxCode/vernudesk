package com.vernudesk.storage.internal;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.vernudesk.storage.StorageException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link FileSystemObjectStorage} (ADR-0009): keys, path traversal, rollback cleanup and deletion. */
class FileSystemObjectStorageTests {

	@TempDir
	Path root;

	@AfterEach
	void clearSynchronization() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void storesAndReadsAnObjectUnderItsOrganizationsPrefix() throws Exception {
		var storage = new FileSystemObjectStorage(root);
		var organizationId = UUID.randomUUID();
		var key = storage.newKey(organizationId);

		storage.put(key, new byte[] { 1, 2, 3 });

		try (var in = storage.open(key)) {
			assertArrayEquals(new byte[] { 1, 2, 3 }, in.readAllBytes());
		}
		assertTrue(key.startsWith(organizationId + "/"));
		assertEquals(7, UUID.fromString(key.substring(37)).version());
		assertEquals(2, UUID.fromString(key.substring(37)).variant());
		assertTrue(Files.isRegularFile(root.resolve(organizationId.toString()).resolve(key.substring(37))));
		try (var files = Files.list(root.resolve(organizationId.toString()))) {
			assertEquals(1, files.count(), "no temporary file is left behind");
		}
	}

	@Test
	void keysAreNeverReused() {
		var storage = new FileSystemObjectStorage(root);
		var organizationId = UUID.randomUUID();

		var first = storage.newKey(organizationId);
		var second = storage.newKey(organizationId);

		assertFalse(first.equals(second));
	}

	@Test
	void keysOutsideTheExpectedFormatAreRefused() {
		var storage = new FileSystemObjectStorage(root);
		var organizationId = UUID.randomUUID();
		var invalid = new String[] { "../" + UUID.randomUUID(), organizationId + "/../../secret",
				"/etc/passwd", "C:\\Windows\\win.ini", organizationId.toString(), organizationId + "/name.pdf",
				organizationId + "/" + UUID.randomUUID() + "/extra", "" };

		for (var key : invalid) {
			assertThrows(IllegalArgumentException.class, () -> storage.put(key, new byte[] { 1 }), key);
			assertThrows(IllegalArgumentException.class, () -> storage.open(key), key);
		}
		assertThrows(IllegalArgumentException.class, () -> storage.open(null));
	}

	@Test
	void aMissingObjectCannotBeOpened() {
		var storage = new FileSystemObjectStorage(root);

		assertThrows(StorageException.class, () -> storage.open(storage.newKey(UUID.randomUUID())));
	}

	@Test
	void anObjectIsDeletedWhenItsTransactionRollsBackAndKeptWhenItCommits() {
		var storage = new FileSystemObjectStorage(root);
		var rolledBack = storage.newKey(UUID.randomUUID());
		var committed = storage.newKey(UUID.randomUUID());

		TransactionSynchronizationManager.initSynchronization();
		storage.put(rolledBack, new byte[] { 1 });
		completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);
		TransactionSynchronizationManager.initSynchronization();
		storage.put(committed, new byte[] { 2 });
		completeTransaction(TransactionSynchronization.STATUS_COMMITTED);

		assertFalse(Files.exists(root.resolve(rolledBack)));
		assertTrue(Files.exists(root.resolve(committed)));
	}

	@Test
	void insideATransactionAnObjectIsDeletedOnlyWhenItCommits() throws Exception {
		var storage = new FileSystemObjectStorage(root);
		var key = storage.newKey(UUID.randomUUID());
		storage.put(key, new byte[] { 1 });

		TransactionSynchronizationManager.initSynchronization();
		storage.delete(key);
		assertTrue(Files.exists(root.resolve(key)), "nothing is deleted before the outcome is known");
		completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);
		assertTrue(Files.exists(root.resolve(key)), "a rolled-back request keeps the file its row refers to");

		TransactionSynchronizationManager.initSynchronization();
		storage.delete(key);
		completeTransaction(TransactionSynchronization.STATUS_COMMITTED);
		assertFalse(Files.exists(root.resolve(key)));
	}

	@Test
	void outsideATransactionAnObjectIsDeletedAtOnceAndAMissingOneIsIgnored() {
		var storage = new FileSystemObjectStorage(root);
		var key = storage.newKey(UUID.randomUUID());
		storage.put(key, new byte[] { 1 });

		storage.delete(key);
		storage.delete(key);

		assertFalse(Files.exists(root.resolve(key)));
		assertThrows(IllegalArgumentException.class, () -> storage.delete("../" + UUID.randomUUID()));
		assertThrows(IllegalArgumentException.class, () -> storage.delete(null));
	}

	private static void completeTransaction(int status) {
		var synchronizations = TransactionSynchronizationManager.getSynchronizations();
		TransactionSynchronizationManager.clearSynchronization();
		synchronizations.forEach(synchronization -> synchronization.afterCompletion(status));
	}
}
