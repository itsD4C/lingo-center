package com.lingo.exception;

/**
 * Base runtime exception for all domain and infrastructure errors in Lingo.
 */
public class LingoException extends RuntimeException {
    public LingoException(String message) {
        super(message);
    }

    public LingoException(String message, Throwable cause) {
        super(message, cause);
    }
}
