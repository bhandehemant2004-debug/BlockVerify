package com.blockverify.dto;

/**
 * Result returned after removing or deauthorizing an institute.
 */
public record RemoveInstituteResponse(
        Long id,
        boolean authorized,
        boolean deleted,
        String txHash,
        String message
) {
}
