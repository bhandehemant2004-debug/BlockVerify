package com.blockverify.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * Public verification response contract. For {@code TAMPERED} results, personal/credential
 * metadata fields remain {@code null} and are omitted from JSON serialization.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record VerificationResponse(
        String status,
        String message,
        String studentName,
        String degreeName,
        String instituteName,
        Instant issuedAt,
        String txHash
) {
    public static VerificationResponse tampered(String message) {
        return new VerificationResponse("TAMPERED", message, null, null, null, null, null);
    }

    public static VerificationResponse valid(
            String studentName, String degreeName, String instituteName, Instant issuedAt, String txHash) {
        return new VerificationResponse(
                "VALID",
                "Credential is authentic and verified on-chain",
                studentName,
                degreeName,
                instituteName,
                issuedAt,
                txHash
        );
    }

    public static VerificationResponse revoked(
            String studentName, String degreeName, String instituteName, Instant issuedAt, String txHash) {
        return new VerificationResponse(
                "REVOKED",
                "Credential was issued but has been revoked by the issuing institute",
                studentName,
                degreeName,
                instituteName,
                issuedAt,
                txHash
        );
    }
}
