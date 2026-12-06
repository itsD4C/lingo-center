package com.lingo.exception;

/**
 * Thrown when attempting to create or import a record with an existing ID.
 */
public class DuplicateIdException extends LingoException {
    public DuplicateIdException(String message) {
        super(message);
    }
}
