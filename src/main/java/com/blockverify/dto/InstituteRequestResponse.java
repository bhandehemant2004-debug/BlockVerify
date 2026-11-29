package com.blockverify.dto;

import com.blockverify.entity.CredentialType;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.RequestStatus;

import java.time.Instant;

/**
 * Institute-facing view of a student verification request (never exposes server file paths).
 */
public record InstituteRequestResponse(
        Long id,
        Long studentId,
        String studentName,
        String studentEmail,
        CredentialType credentialType,
        String enrollmentNo,
        String degreeName,
        int fileCount,
        RequestStatus status,
        String rejectReason,
        Instant createdAt,
        Instant reviewedAt
) {
    public static InstituteRequestResponse from(DocumentRequest request) {
        String rawPaths = request.getFilePath();
        int count = (rawPaths == null || rawPaths.isBlank()) ? 0 : rawPaths.split(",").length;
        return new InstituteRequestResponse(
                request.getId(),
                request.getStudent().getId(),
                request.getStudent().getFullName(),
                request.getStudent().getEmail(),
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
