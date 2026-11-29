package com.blockverify.service;

import com.blockverify.blockchain.BlockchainService;
import com.blockverify.dto.CredentialResponse;
import com.blockverify.dto.InstituteRequestResponse;
import com.blockverify.dto.RejectRequest;
import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialStatus;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.Institute;
import com.blockverify.entity.RequestStatus;
import com.blockverify.entity.Role;
import com.blockverify.exception.BadRequestException;
import com.blockverify.exception.ConflictException;
import com.blockverify.exception.ForbiddenOperationException;
import com.blockverify.exception.ResourceNotFoundException;
import com.blockverify.repository.CredentialRepository;
import com.blockverify.repository.DocumentRequestRepository;
import com.blockverify.repository.InstituteRepository;
import com.blockverify.util.CredentialPdfService;
import com.blockverify.util.CredentialPdfService.CredentialPdfData;
import com.blockverify.util.FileStorageService;
import com.blockverify.util.FileStorageService.StoredCredentialPaths;
import com.blockverify.util.FileStorageService.StoredFile;
import com.blockverify.util.HashService;
import com.blockverify.util.QrService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Institute portal operations for reviewing pending requests, downloading student proofs,
 * approving/issuing credentials on-chain, and revoking issued credentials with strict ownership checks.
 */
@Service
@RequiredArgsConstructor
public class InstituteService {

    private final InstituteRepository instituteRepository;
    private final DocumentRequestRepository documentRequestRepository;
    private final CredentialRepository credentialRepository;
    private final FileStorageService fileStorageService;
    private final QrService qrService;
    private final CredentialPdfService credentialPdfService;
    private final HashService hashService;
    private final BlockchainService blockchainService;

    @Transactional(readOnly = true)
    public List<InstituteRequestResponse> listRequests(Long instituteUserId, RequestStatus status) {
        Institute institute = requireInstituteByUserId(instituteUserId);
        RequestStatus effectiveStatus = status == null ? RequestStatus.PENDING : status;
        return documentRequestRepository
                .findByInstituteIdAndStatusOrderByCreatedAtDesc(institute.getId(), effectiveStatus)
                .stream()
                .map(InstituteRequestResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public StoredFile downloadRequestDocument(Long instituteUserId, Long requestId, int index) {
        Institute institute = requireInstituteByUserId(instituteUserId);
        DocumentRequest request = requireOwnedRequest(requestId, institute.getId());

        String rawPaths = request.getFilePath();
        if (rawPaths == null || rawPaths.isBlank()) {
            throw new ResourceNotFoundException("No documents attached to request");
        }
        String[] paths = rawPaths.split(",");
        if (index < 0 || index >= paths.length) {
            throw new BadRequestException("Invalid document index: " + index);
        }
        return fileStorageService.loadStoredFile(paths[index]);
    }

    /**
     * Approves a pending request atomically in the required order:
     * 1) generate UID, 2) build QR PNG, 3) generate PDF with QR embedded,
     * 4) compute SHA-256 of final PDF bytes, 5) call issueCredential on-chain & wait for receipt,
     * 6) store PDF/QR files, save credentials row, and mark request APPROVED.
     * If the blockchain call fails, the transaction rolls back with no DB record or orphan files.
     */
    @Transactional
    public CredentialResponse approveRequest(Long instituteUserId, Long requestId) {
        Institute institute = requireInstituteByUserId(instituteUserId);
        if (!Boolean.TRUE.equals(institute.getAuthorized())) {
            throw new BadRequestException("Institute is not authorized on-chain to issue credentials");
        }

        DocumentRequest request = requireOwnedRequest(requestId, institute.getId());
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("Only pending requests can be approved");
        }

        Instant issuedAt = Instant.now();
        String credentialUid = UUID.randomUUID().toString();
        String degreeName = resolveDegreeName(request);

        byte[] qrPngBytes = qrService.generateVerificationQrPng(credentialUid);
        byte[] pdfBytes = credentialPdfService.generateCredentialPdf(
                new CredentialPdfData(
                        credentialUid,
                        request.getStudent().getFullName(),
                        degreeName,
                        institute.getName(),
                        request.getEnrollmentNo(),
                        issuedAt
                ),
                qrPngBytes
        );
        String docHash = hashService.sha256Hex(pdfBytes);

        // On-chain call must succeed and return a confirmed receipt before persisting DB state/files.
        String txHash = blockchainService.issueCredential(docHash, institute.getEncryptedPk());

        StoredCredentialPaths storedPaths = fileStorageService.storeCredentialFiles(credentialUid, pdfBytes, qrPngBytes);
        try {
            Credential credential = credentialRepository.save(Credential.builder()
                    .credentialUid(credentialUid)
                    .request(request)
                    .student(request.getStudent())
                    .institute(institute)
                    .studentName(request.getStudent().getFullName())
                    .degreeName(degreeName)
                    .docHash(docHash)
                    .pdfPath(storedPaths.pdfPath())
                    .qrPath(storedPaths.qrPath())
                    .txHash(txHash)
                    .status(CredentialStatus.VALID)
                    .issuedAt(issuedAt)
                    .build());

            request.setStatus(RequestStatus.APPROVED);
            request.setReviewedAt(issuedAt);
            documentRequestRepository.save(request);

            return CredentialResponse.from(credential);
        } catch (RuntimeException ex) {
            fileStorageService.deleteQuietly(List.of(storedPaths.pdfPath(), storedPaths.qrPath()));
            throw ex;
        }
    }

    @Transactional
    public InstituteRequestResponse rejectRequest(
            Long instituteUserId, Long requestId, RejectRequest rejectRequest) {
        Institute institute = requireInstituteByUserId(instituteUserId);
        DocumentRequest request = requireOwnedRequest(requestId, institute.getId());

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("Only pending requests can be rejected");
        }

        request.setStatus(RequestStatus.REJECTED);
        request.setRejectReason(rejectRequest.reason().trim());
        request.setReviewedAt(Instant.now());

        return InstituteRequestResponse.from(documentRequestRepository.save(request));
    }

    /**
     * Revokes a previously issued credential on-chain and updates DB state atomically.
     */
    @Transactional
    public CredentialResponse revokeCredential(Long instituteUserId, Long credentialId) {
        Institute institute = requireInstituteByUserId(instituteUserId);
        Credential credential = credentialRepository.findById(credentialId)
                .orElseThrow(() -> new ResourceNotFoundException("Credential not found: " + credentialId));

        if (!credential.getInstitute().getId().equals(institute.getId())) {
            throw new ForbiddenOperationException("You do not have permission to revoke this credential");
        }
        if (credential.getStatus() == CredentialStatus.REVOKED) {
            throw new ConflictException("Credential is already revoked");
        }

        String revokeTxHash = blockchainService.revokeCredential(
                credential.getDocHash(), institute.getEncryptedPk());

        credential.setStatus(CredentialStatus.REVOKED);
        credential.setRevokeTxHash(revokeTxHash);
        credential.setRevokedAt(Instant.now());

        return CredentialResponse.from(credentialRepository.save(credential));
    }

    @Transactional(readOnly = true)
    public List<CredentialResponse> listCredentials(Long instituteUserId) {
        Institute institute = requireInstituteByUserId(instituteUserId);
        return credentialRepository.findByInstituteIdOrderByIssuedAtDesc(institute.getId()).stream()
                .map(CredentialResponse::from)
                .toList();
    }

    protected Institute requireInstituteByUserId(Long userId) {
        Institute institute = instituteRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Institute profile not found"));
        if (institute.getUser().getRole() != Role.INSTITUTE
                || !Boolean.TRUE.equals(institute.getUser().getEnabled())) {
            throw new ForbiddenOperationException("Institute account is not active");
        }
        return institute;
    }

    protected DocumentRequest requireOwnedRequest(Long requestId, Long instituteId) {
        DocumentRequest request = documentRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Document request not found: " + requestId));
        if (!request.getInstitute().getId().equals(instituteId)) {
            throw new ForbiddenOperationException("You do not have permission to access this request");
        }
        return request;
    }

    private String resolveDegreeName(DocumentRequest request) {
        String degree = request.getDegreeName();
        if (degree != null && !degree.isBlank()) {
            return degree.trim();
        }
        return request.getCredentialType().name();
    }
}
