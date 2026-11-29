package com.blockverify.blockchain;

import java.time.Instant;

/**
 * Result returned when querying credential status on the smart contract.
 */
public record OnChainVerificationResult(
        boolean exists,
        boolean revoked,
        String issuer,
        Instant issuedAt
) {
}
