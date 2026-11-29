package com.blockverify.dto;

import com.blockverify.entity.Institute;

import java.time.Instant;

/**
 * Public-safe representation of an institute (never exposes encrypted private keys).
 */
public record InstituteResponse(
        Long id,
        String name,
        String code,
        String email,
        String walletAddress,
        boolean authorized,
        String authorizeTxHash,
        boolean enabled,
        Instant createdAt
) {
    public static InstituteResponse from(Institute institute) {
        return new InstituteResponse(
                institute.getId(),
                institute.getName(),
                institute.getCode(),
                institute.getUser().getEmail(),
                institute.getWalletAddress(),
                Boolean.TRUE.equals(institute.getAuthorized()),
                institute.getAuthorizeTxHash(),
                Boolean.TRUE.equals(institute.getUser().getEnabled()),
                institute.getCreatedAt()
        );
    }
}
