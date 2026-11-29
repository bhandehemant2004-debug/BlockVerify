package com.blockverify.dto;

import com.blockverify.entity.Role;

/**
 * Authentication response containing the issued JWT and basic account metadata.
 */
public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        String email,
        String fullName,
        Role role
) {
}
