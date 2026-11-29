package com.blockverify.service;

import com.blockverify.blockchain.BlockchainService;
import com.blockverify.dto.AdminStatsResponse;
import com.blockverify.dto.CreateInstituteRequest;
import com.blockverify.dto.InstituteResponse;
import com.blockverify.dto.RemoveInstituteResponse;
import com.blockverify.entity.CredentialStatus;
import com.blockverify.entity.Institute;
import com.blockverify.entity.Role;
import com.blockverify.entity.User;
import com.blockverify.exception.BadRequestException;
import com.blockverify.exception.ConflictException;
import com.blockverify.exception.ResourceNotFoundException;
import com.blockverify.repository.CredentialRepository;
import com.blockverify.repository.DocumentRequestRepository;
import com.blockverify.repository.InstituteRepository;
import com.blockverify.repository.UserRepository;
import com.blockverify.util.CryptoUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.utils.Numeric;

import java.security.InvalidAlgorithmParameterException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.util.List;

/**
 * Administrative operations for managing institutes, on-chain authorization, and system stats.
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final InstituteRepository instituteRepository;
    private final DocumentRequestRepository documentRequestRepository;
    private final CredentialRepository credentialRepository;
    private final PasswordEncoder passwordEncoder;
    private final CryptoUtil cryptoUtil;
    private final BlockchainService blockchainService;

    /**
     * Creates an INSTITUTE user account, generates a fresh Web3j Ethereum wallet,
     * AES-encrypts its private key, and persists the institute profile.
     */
    @Transactional
    public InstituteResponse createInstitute(CreateInstituteRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedCode = request.code().trim().toUpperCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }
        if (instituteRepository.existsByCode(normalizedCode)) {
            throw new ConflictException("Institute code is already registered");
        }

        String displayName = (request.fullName() != null && !request.fullName().isBlank())
                ? request.fullName().trim()
                : request.name().trim();

        User user = userRepository.save(User.builder()
                .fullName(displayName)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(Role.INSTITUTE)
                .enabled(Boolean.TRUE)
                .build());

        ECKeyPair keyPair = generateWalletKeyPair();
        String walletAddress = Keys.toChecksumAddress(Keys.getAddress(keyPair));
        String privateKeyHex = Numeric.toHexStringNoPrefixZeroPadded(keyPair.getPrivateKey(), 64);
        String encryptedPk = cryptoUtil.encrypt(privateKeyHex);

        Institute institute = instituteRepository.save(Institute.builder()
                .user(user)
                .name(request.name().trim())
                .code(normalizedCode)
                .walletAddress(walletAddress)
                .encryptedPk(encryptedPk)
                .authorized(Boolean.FALSE)
                .build());

        return InstituteResponse.from(institute);
    }

    @Transactional(readOnly = true)
    public List<InstituteResponse> listInstitutes() {
        return instituteRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(InstituteResponse::from)
                .toList();
    }

    /**
     * Authorizes the institute's wallet on-chain via {@link BlockchainService} and records the tx hash.
     */
    @Transactional
    public InstituteResponse authorizeInstitute(Long instituteId) {
        Institute institute = instituteRepository.findById(instituteId)
                .orElseThrow(() -> new ResourceNotFoundException("Institute not found: " + instituteId));

        if (!Boolean.TRUE.equals(institute.getUser().getEnabled())) {
            throw new BadRequestException("Cannot authorize a disabled institute");
        }
        if (Boolean.TRUE.equals(institute.getAuthorized())) {
            throw new ConflictException("Institute is already authorized");
        }

        String txHash = blockchainService.authorizeInstitute(institute.getWalletAddress());
        institute.setAuthorized(Boolean.TRUE);
        institute.setAuthorizeTxHash(txHash);

        return InstituteResponse.from(instituteRepository.save(institute));
    }

    /**
     * Revokes on-chain authorization if authorized, and either deletes an unused institute
     * or disables login access when dependent requests/credentials exist.
     */
    @Transactional
    public RemoveInstituteResponse removeInstitute(Long instituteId) {
        Institute institute = instituteRepository.findById(instituteId)
                .orElseThrow(() -> new ResourceNotFoundException("Institute not found: " + instituteId));

        String txHash = null;
        if (Boolean.TRUE.equals(institute.getAuthorized())) {
            txHash = blockchainService.removeInstitute(institute.getWalletAddress());
        }

        if (!documentRequestRepository.existsByInstituteId(instituteId)) {
            User account = institute.getUser();
            instituteRepository.delete(institute);
            instituteRepository.flush();
            userRepository.delete(account);
            return new RemoveInstituteResponse(
                    instituteId, false, true, txHash, "Institute removed and deauthorized");
        }

        institute.setAuthorized(Boolean.FALSE);
        institute.getUser().setEnabled(Boolean.FALSE);
        instituteRepository.save(institute);
        return new RemoveInstituteResponse(
                instituteId,
                false,
                false,
                txHash,
                "Institute deauthorized and disabled (existing records preserved)");
    }

    @Transactional(readOnly = true)
    public AdminStatsResponse getStats() {
        long totalIssued = credentialRepository.count();
        long validCount = credentialRepository.countByStatus(CredentialStatus.VALID);
        long revokedCount = credentialRepository.countByStatus(CredentialStatus.REVOKED);
        long totalInstitutes = instituteRepository.count();
        long authorizedInstitutes = instituteRepository.countByAuthorizedTrue();
        return new AdminStatsResponse(totalIssued, validCount, revokedCount, totalInstitutes, authorizedInstitutes);
    }

    private ECKeyPair generateWalletKeyPair() {
        try {
            return Keys.createEcKeyPair();
        } catch (InvalidAlgorithmParameterException | NoSuchAlgorithmException | NoSuchProviderException ex) {
            throw new IllegalStateException("Failed to generate Ethereum wallet key pair", ex);
        }
    }
}
