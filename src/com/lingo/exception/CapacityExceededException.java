package com.lingo.exception;

/**
 * Thrown when a global limit (such as maximum total courses) is exceeded.
 */
public class CapacityExceededException extends LingoException {
    public CapacityExceededException(String message) {
        super(message);
    }
}
