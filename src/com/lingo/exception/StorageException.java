package com.lingo.exception;

/**
 * Thrown when reading from or writing to persistent storage or audit log fails.
 */
public class StorageException extends LingoException {
    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
