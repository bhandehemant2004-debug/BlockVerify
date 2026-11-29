package com.blockverify.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a new institute profile and login account.
 */
public record CreateInstituteRequest(
        @NotBlank(message = "Institute name is required")
        @Size(max = 200, message = "Institute name must not exceed 200 characters")
        String name,

        @NotBlank(message = "Institute code is required")
        @Size(max = 50, message = "Institute code must not exceed 50 characters")
        String code,

        @Size(max = 100, message = "Full name must not exceed 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
        String password
) {
}
