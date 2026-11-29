package com.blockverify.service;

import com.blockverify.dto.AuthorizedInstituteResponse;
import com.blockverify.dto.CredentialResponse;
import com.blockverify.dto.StudentRequestResponse;
import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialType;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.Institute;
import com.blockverify.entity.RequestStatus;
import com.blockverify.entity.Role;
import com.blockverify.entity.User;
import com.blockverify.exception.BadRequestException;
import com.blockverify.exception.ForbiddenOperationException;
import com.blockverify.exception.ResourceNotFoundException;
import com.blockverify.repository.CredentialRepository;
import com.blockverify.repository.DocumentRequestRepository;
import com.blockverify.repository.InstituteRepository;
import com.blockverify.repository.UserRepository;
import com.blockverify.util.FileStorageService;
import com.blockverify.util.FileStorageService.StoredFile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Student portal operations: browsing authorized institutes, uploading proof requests,
 * and tracking own request status.
 */
@Service
@RequiredArgsConstructor
public class StudentService {

    private final UserRepository userRepository;
    private final InstituteRepository instituteRepository;
    private final DocumentRequestRepository documentRequestRepository;
    private final CredentialRepository credentialRepository;
    private final FileStorageService fileStorageService;

    @Transactional(readOnly = true)
    public List<AuthorizedInstituteResponse> listAuthorizedInstitutes() {
        return instituteRepository.findByAuthorizedTrueAndUserEnabledTrueOrderByNameAsc().stream()
                .map(AuthorizedInstituteResponse::from)
                .toList();
    }

    @Transactional
    public StudentRequestResponse submitRequest(
            Long studentId,
            Long instituteId,
            CredentialType credentialType,
            String enrollmentNo,
            String degreeName,
            List<MultipartFile> files) {

        User student = requireStudent(studentId);
        Institute institute = instituteRepository.findById(instituteId)
                .orElseThrow(() -> new ResourceNotFoundException("Institute not found: " + instituteId));

        if (!Boolean.TRUE.equals(institute.getAuthorized())
                || !Boolean.TRUE.equals(institute.getUser().getEnabled())) {
            throw new BadRequestException("Selected institute is not authorized");
        }

        String cleanEnrollmentNo = trimOrNull(enrollmentNo);
        if (cleanEnrollmentNo != null && cleanEnrollmentNo.length() > 50) {
            throw new BadRequestException("Enrollment number must not exceed 50 characters");
        }

        String cleanDegreeName = trimOrNull(degreeName);
        if (credentialType == CredentialType.DEGREE && cleanDegreeName == null) {
            throw new BadRequestException("Degree name is required for DEGREE credential requests");
        }
        if (cleanDegreeName != null && cleanDegreeName.length() > 150) {
            throw new BadRequestException("Degree name must not exceed 150 characters");
        }

        List<String> storedPaths = fileStorageService.storeStudentProofs(student.getId(), files);
        String joinedPaths = String.join(",", storedPaths);
        if (joinedPaths.length() > 500) {
            fileStorageService.deleteQuietly(storedPaths);
            throw new BadRequestException("Too many files attached");
        }

        try {
            DocumentRequest saved = documentRequestRepository.save(DocumentRequest.builder()
                    .student(student)
                    .institute(institute)
                    .credentialType(credentialType)
                    .enrollmentNo(cleanEnrollmentNo)
                    .degreeName(cleanDegreeName)
                    .filePath(joinedPaths)
                    .status(RequestStatus.PENDING)
                    .build());
            return StudentRequestResponse.from(saved);
        } catch (RuntimeException ex) {
            fileStorageService.deleteQuietly(storedPaths);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<StudentRequestResponse> getMyRequests(Long studentId) {
        requireStudent(studentId);
        return documentRequestRepository.findByStudentIdOrderByCreatedAtDesc(studentId).stream()
                .map(StudentRequestResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CredentialResponse> getMyCredentials(Long studentId) {
        requireStudent(studentId);
        return credentialRepository.findByStudentIdOrderByIssuedAtDesc(studentId).stream()
                .map(CredentialResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public StoredFile downloadCredentialPdf(Long studentId, Long credentialId) {
        Credential credential = requireOwnedCredential(studentId, credentialId);
        return fileStorageService.loadStoredFile(credential.getPdfPath());
    }

    @Transactional(readOnly = true)
    public StoredFile downloadCredentialQr(Long studentId, Long credentialId) {
        Credential credential = requireOwnedCredential(studentId, credentialId);
        return fileStorageService.loadStoredFile(credential.getQrPath());
    }

    private Credential requireOwnedCredential(Long studentId, Long credentialId) {
        requireStudent(studentId);
        Credential credential = credentialRepository.findById(credentialId)
                .orElseThrow(() -> new ResourceNotFoundException("Credential not found: " + credentialId));
        if (!credential.getStudent().getId().equals(studentId)) {
            throw new ForbiddenOperationException("You do not have permission to access this credential");
        }
        return credential;
    }

    private User requireStudent(Long studentId) {
        User user = userRepository.findById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student account not found"));
        if (user.getRole() != Role.STUDENT) {
            throw new ForbiddenOperationException("Only student accounts can perform this operation");
        }
        return user;
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
