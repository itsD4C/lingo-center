package com.lingo.exception;

/**
 * Thrown when input data violates business constraints or format rules.
 */
public class ValidationException extends LingoException {
    public ValidationException(String message) {
        super(message);
    }
}
