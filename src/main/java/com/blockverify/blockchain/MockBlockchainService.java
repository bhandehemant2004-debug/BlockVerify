package com.blockverify.blockchain;

import com.blockverify.exception.BlockchainException;
import com.blockverify.util.CryptoUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory mock implementation of {@link BlockchainService} for dev and test profiles.
 */
@Slf4j
@Service
@Profile({"dev", "test"})
@RequiredArgsConstructor
public class MockBlockchainService implements BlockchainService {

    private final CryptoUtil cryptoUtil;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Boolean> authorizedInstitutes = new ConcurrentHashMap<>();
    private final Map<String, MockCredentialState> credentials = new ConcurrentHashMap<>();

    @Override
    public String authorizeInstitute(String instituteWalletAddress) {
        String normalized = normalizeAddress(instituteWalletAddress);
        authorizedInstitutes.put(normalized, Boolean.TRUE);
        String txHash = generateTxHash();
        log.info("MockBlockchain: authorized institute {} (tx={})", normalized, txHash);
        return txHash;
    }

    @Override
    public String removeInstitute(String instituteWalletAddress) {
        String normalized = normalizeAddress(instituteWalletAddress);
        authorizedInstitutes.put(normalized, Boolean.FALSE);
        String txHash = generateTxHash();
        log.info("MockBlockchain: removed institute {} (tx={})", normalized, txHash);
        return txHash;
    }

    @Override
    public String issueCredential(String docHashHex, String encryptedInstitutePrivateKey) {
        String issuer = deriveAddressFromEncryptedKey(encryptedInstitutePrivateKey);
        if (!Boolean.TRUE.equals(authorizedInstitutes.get(issuer))) {
            throw new BlockchainException("Institute wallet is not authorized on-chain: " + issuer);
        }
        String normalizedHash = normalizeHash(docHashHex);
        MockCredentialState existing = credentials.putIfAbsent(
                normalizedHash, new MockCredentialState(issuer, Instant.now(), false));
        if (existing != null) {
            throw new BlockchainException("Credential hash already exists on-chain");
        }
        String txHash = generateTxHash();
        log.info("MockBlockchain: issued credential hash={} issuer={} (tx={})", normalizedHash, issuer, txHash);
        return txHash;
    }

    @Override
    public String revokeCredential(String docHashHex, String encryptedInstitutePrivateKey) {
        String issuer = deriveAddressFromEncryptedKey(encryptedInstitutePrivateKey);
        String normalizedHash = normalizeHash(docHashHex);
        MockCredentialState state = credentials.get(normalizedHash);
        if (state == null) {
            throw new BlockchainException("Credential hash not found on-chain");
        }
        if (!state.issuer().equalsIgnoreCase(issuer)) {
            throw new BlockchainException("Only original issuer can revoke credential");
        }
        if (state.revoked()) {
            throw new BlockchainException("Credential is already revoked on-chain");
        }
        credentials.put(normalizedHash, new MockCredentialState(state.issuer(), state.issuedAt(), true));
        String txHash = generateTxHash();
        log.info("MockBlockchain: revoked credential hash={} (tx={})", normalizedHash, txHash);
        return txHash;
    }

    @Override
    public OnChainVerificationResult verifyCredential(String docHashHex) {
        String normalizedHash = normalizeHash(docHashHex);
        MockCredentialState state = credentials.get(normalizedHash);
        if (state == null) {
            return new OnChainVerificationResult(false, false, null, null);
        }
        return new OnChainVerificationResult(true, state.revoked(), state.issuer(), state.issuedAt());
    }

    public boolean isInstituteAuthorized(String walletAddress) {
        return Boolean.TRUE.equals(authorizedInstitutes.get(normalizeAddress(walletAddress)));
    }

    public void reset() {
        authorizedInstitutes.clear();
        credentials.clear();
    }

    private String deriveAddressFromEncryptedKey(String encryptedPrivateKey) {
        String rawPrivateKey = cryptoUtil.decrypt(encryptedPrivateKey);
        return Credentials.create(rawPrivateKey).getAddress().toLowerCase();
    }

    private String normalizeAddress(String address) {
        return address == null ? "" : address.trim().toLowerCase();
    }

    private String normalizeHash(String hash) {
        if (hash == null) {
            return "";
        }
        String cleaned = hash.trim().toLowerCase();
        return cleaned.startsWith("0x") ? cleaned.substring(2) : cleaned;
    }

    private String generateTxHash() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return "0x" + HexFormat.of().formatHex(bytes);
    }

    private record MockCredentialState(String issuer, Instant issuedAt, boolean revoked) {
    }
}
