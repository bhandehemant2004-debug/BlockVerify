package com.blockverify.exception;

/**
 * Thrown when a requested entity or file does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
