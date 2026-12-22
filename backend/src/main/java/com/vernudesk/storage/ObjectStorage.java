package com.vernudesk.storage;

import java.io.InputStream;
import java.util.UUID;

/**
 * Stores private binary objects under keys that the backend generates (ADR-0009).
 *
 * <p>It authorizes nothing: callers check access to the business resource first and never expose
 * keys or storage paths to clients. Keys have the form {@code {organizationId}/{uuid v7}}, so an
 * object always lives under its organization's prefix.
 */
public interface ObjectStorage {

	/** A new, unused key under the organization's prefix. */
	String newKey(UUID organizationId);

	/**
	 * Stores the content under the key. Inside a transaction, the object is deleted again if the
	 * transaction rolls back, so that a failed request leaves no file behind.
	 *
	 * @throws IllegalArgumentException if the key was not produced by {@link #newKey}
	 * @throws StorageException if the object cannot be written
	 */
	void put(String key, byte[] content);

	/**
	 * Opens the object for reading; the caller closes the stream.
	 *
	 * @throws StorageException if the object does not exist or cannot be read
	 */
	InputStream open(String key);

	/**
	 * Deletes the object, if it exists. Inside a transaction it is deleted only once the
	 * transaction commits, so a request that rolls back keeps the file its row still refers to. A
	 * file that cannot be deleted after the commit is left behind: it grants no access, because
	 * nothing refers to it any more.
	 *
	 * @throws IllegalArgumentException if the key was not produced by {@link #newKey}
	 * @throws StorageException outside a transaction, if the object cannot be deleted
	 */
	void delete(String key);
}
