package com.blockverify.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for rejecting a pending student document request.
 */
public record RejectRequest(
        @NotBlank(message = "Reject reason is required")
        @Size(max = 500, message = "Reject reason must not exceed 500 characters")
        String reason
) {
}
