package com.vernudesk.storage;

/** An object could not be written or read. Its message never reaches clients. */
public class StorageException extends RuntimeException {

	public StorageException(String message, Throwable cause) {
		super(message, cause);
	}
}
