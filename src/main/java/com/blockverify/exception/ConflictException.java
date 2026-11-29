package com.blockverify.exception;

/**
 * Thrown when an operation conflicts with existing state (e.g. duplicate email or already reviewed).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
