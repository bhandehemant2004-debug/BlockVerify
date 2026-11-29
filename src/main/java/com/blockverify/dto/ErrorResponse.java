package com.blockverify.dto;

import java.time.Instant;

/**
 * Standard JSON error payload returned by {@link com.blockverify.exception.GlobalExceptionHandler}
 * and security error handlers.
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path
) {
}
