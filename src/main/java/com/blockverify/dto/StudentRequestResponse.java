package com.blockverify.dto;

import com.blockverify.entity.CredentialType;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.RequestStatus;

import java.time.Instant;

/**
 * Student-facing view of a submitted document verification request (never exposes server file paths).
 */
public record StudentRequestResponse(
        Long id,
        Long instituteId,
        String instituteName,
        String instituteCode,
        CredentialType credentialType,
        String enrollmentNo,
        String degreeName,
        int fileCount,
        RequestStatus status,
        String rejectReason,
        Instant createdAt,
        Instant reviewedAt
) {
    public static StudentRequestResponse from(DocumentRequest request) {
        String rawPaths = request.getFilePath();
        int count = (rawPaths == null || rawPaths.isBlank()) ? 0 : rawPaths.split(",").length;
        return new StudentRequestResponse(
                request.getId(),
                request.getInstitute().getId(),
                request.getInstitute().getName(),
                request.getInstitute().getCode(),
                request.getCredentialType(),
                request.getEnrollmentNo(),
                request.getDegreeName(),
                count,
                request.getStatus(),
                request.getRejectReason(),
                request.getCreatedAt(),
                request.getReviewedAt()
        );
    }
}
