package com.blockverify.dto;

import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialStatus;

import java.time.Instant;

/**
 * Safe representation of an issued credential (never exposes server file paths).
 */
public record CredentialResponse(
        Long id,
        String credentialUid,
        Long requestId,
        Long studentId,
        String studentName,
        String degreeName,
        Long instituteId,
        String instituteName,
        String docHash,
        String txHash,
        String revokeTxHash,
        CredentialStatus status,
        Instant issuedAt,
        Instant revokedAt
) {
    public static CredentialResponse from(Credential credential) {
        return new CredentialResponse(
                credential.getId(),
                credential.getCredentialUid(),
                credential.getRequest().getId(),
                credential.getStudent().getId(),
                credential.getStudentName(),
                credential.getDegreeName(),
                credential.getInstitute().getId(),
                credential.getInstitute().getName(),
                credential.getDocHash(),
                credential.getTxHash(),
                credential.getRevokeTxHash(),
                credential.getStatus(),
                credential.getIssuedAt(),
                credential.getRevokedAt()
        );
    }
}
