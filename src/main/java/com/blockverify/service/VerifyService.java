package com.blockverify.service;

import com.blockverify.blockchain.BlockchainService;
import com.blockverify.blockchain.OnChainVerificationResult;
import com.blockverify.config.StorageProperties;
import com.blockverify.dto.VerificationResponse;
import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialStatus;
import com.blockverify.exception.BadRequestException;
import com.blockverify.repository.CredentialRepository;
import com.blockverify.util.HashService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Public credential verification service checking both database records and on-chain state.
 */
@Service
@RequiredArgsConstructor
public class VerifyService {

    private static final byte[] PDF_MAGIC = new byte[]{'%', 'P', 'D', 'F', '-'};

    private final CredentialRepository credentialRepository;
    private final BlockchainService blockchainService;
    private final HashService hashService;
    private final StorageProperties storageProperties;

    @Transactional(readOnly = true)
    public VerificationResponse verifyByUid(String uid) {
        if (uid == null || uid.isBlank()) {
            return VerificationResponse.tampered("Credential UID is required");
        }
        return credentialRepository.findByCredentialUid(uid.trim())
                .map(this::evaluateCredential)
                .orElseGet(() -> VerificationResponse.tampered("No credential found for the supplied UID"));
    }

    @Transactional(readOnly = true)
    public VerificationResponse verifyByUploadedPdf(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException("Please upload a non-empty PDF file");
        }
        if (file.getSize() > storageProperties.getMaxFileSizeBytes()) {
            throw new BadRequestException("Uploaded PDF exceeds maximum allowed size");
        }
        validatePdfSignature(file);

        String docHash;
        try (InputStream in = file.getInputStream()) {
            docHash = hashService.sha256Hex(in);
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read uploaded PDF");
        }

        OnChainVerificationResult onChain = blockchainService.verifyCredential(docHash);
        if (!onChain.exists()) {
            return VerificationResponse.tampered("Document hash not found on blockchain — file may be tampered or unissued");
        }

        return credentialRepository.findByDocHash(docHash)
                .map(cred -> buildResult(cred, onChain))
                .orElseGet(() -> VerificationResponse.tampered("No credential metadata matches this document hash"));
    }

    private VerificationResponse evaluateCredential(Credential credential) {
        OnChainVerificationResult onChain = blockchainService.verifyCredential(credential.getDocHash());
        if (!onChain.exists()) {
            return VerificationResponse.tampered("Credential hash is missing from blockchain registry");
        }
        return buildResult(credential, onChain);
    }

    private VerificationResponse buildResult(Credential credential, OnChainVerificationResult onChain) {
        boolean revoked = onChain.revoked() || credential.getStatus() == CredentialStatus.REVOKED;
        if (revoked) {
            return VerificationResponse.revoked(
                    credential.getStudentName(),
                    credential.getDegreeName(),
                    credential.getInstitute().getName(),
                    credential.getIssuedAt(),
                    credential.getTxHash()
            );
        }
        return VerificationResponse.valid(
                credential.getStudentName(),
                credential.getDegreeName(),
                credential.getInstitute().getName(),
                credential.getIssuedAt(),
                credential.getTxHash()
        );
    }

    private void validatePdfSignature(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] header = in.readNBytes(PDF_MAGIC.length);
            if (!Arrays.equals(header, PDF_MAGIC)) {
                throw new BadRequestException("Uploaded file is not a valid PDF document");
            }
        } catch (IOException ex) {
            throw new BadRequestException("Unable to inspect uploaded file");
        }
    }
}
