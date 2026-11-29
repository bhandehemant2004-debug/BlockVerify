package com.blockverify.dto;

/**
 * Aggregate credential and institute statistics for the admin dashboard.
 */
public record AdminStatsResponse(
        long totalIssued,
        long validCount,
        long revokedCount,
        long totalInstitutes,
        long authorizedInstitutes
) {
}
