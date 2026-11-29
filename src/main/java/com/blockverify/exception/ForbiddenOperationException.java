package com.blockverify.exception;

/**
 * Thrown when the authenticated actor lacks ownership or permission for the target resource.
 */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
