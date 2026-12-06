package com.lingo.exception;

/**
 * Thrown when a requested entity cannot be found by its identifier.
 */
public class EntityNotFoundException extends LingoException {
    public EntityNotFoundException(String message) {
        super(message);
    }
}
