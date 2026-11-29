package com.blockverify.exception;

/**
 * Thrown when request input or state violates business validation rules.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
