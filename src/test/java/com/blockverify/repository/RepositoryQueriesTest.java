package com.blockverify.repository;

import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialStatus;
import com.blockverify.entity.CredentialType;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.Institute;
import com.blockverify.entity.RequestStatus;
import com.blockverify.entity.Role;
import com.blockverify.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class RepositoryQueriesTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InstituteRepository instituteRepository;

    @Autowired
    private DocumentRequestRepository documentRequestRepository;

    @Autowired
    private CredentialRepository credentialRepository;

    @Test
    void savesEntitiesAndExecutesRequiredQueries() {
        User student = userRepository.save(User.builder()
                .fullName("Ramesh Kumar")
                .email("ramesh@example.com")
                .passwordHash("$2a$10$dummyhashvalue")
                .role(Role.STUDENT)
                .build());

        User instituteUser = userRepository.save(User.builder()
                .fullName("Nagpur University Admin")
                .email("registrar@nagpur.edu")
                .passwordHash("$2a$10$dummyhashvalue")
                .role(Role.INSTITUTE)
                .build());

        Institute institute = instituteRepository.save(Institute.builder()
                .user(instituteUser)
                .name("Nagpur University")
                .code("NGP01")
                .walletAddress("0x1234567890abcdef1234567890abcdef12345678")
                .authorized(true)
                .build());

        DocumentRequest pendingRequest = documentRequestRepository.save(DocumentRequest.builder()
                .student(student)
                .institute(institute)
                .credentialType(CredentialType.DEGREE)
                .enrollmentNo("EN2026001")
                .degreeName("B.Tech Computer Science")
                .filePath("uploads/proof1.pdf")
                .status(RequestStatus.PENDING)
                .build());

        DocumentRequest approvedRequest = documentRequestRepository.save(DocumentRequest.builder()
                .student(student)
                .institute(institute)
                .credentialType(CredentialType.DEGREE)
                .enrollmentNo("EN2026002")
                .degreeName("B.Tech Computer Science")
                .filePath("uploads/proof2.pdf")
                .status(RequestStatus.APPROVED)
                .build());

        String uid = UUID.randomUUID().toString();
        String docHash = "a".repeat(64);
        credentialRepository.save(Credential.builder()
                .credentialUid(uid)
                .request(approvedRequest)
                .student(student)
                .institute(institute)
                .studentName(student.getFullName())
                .degreeName("B.Tech Computer Science")
                .docHash(docHash)
                .pdfPath("uploads/cred.pdf")
                .qrPath("uploads/cred.png")
                .txHash("0x" + "b".repeat(64))
                .status(CredentialStatus.VALID)
                .build());

        List<DocumentRequest> pending = documentRequestRepository.findPendingByInstituteId(institute.getId());
        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).getId()).isEqualTo(pendingRequest.getId());

        assertThat(credentialRepository.findByCredentialUid(uid))
                .isPresent()
                .get()
                .extracting(Credential::getDocHash)
                .isEqualTo(docHash);

        assertThat(credentialRepository.findByDocHash(docHash))
                .isPresent()
                .get()
                .extracting(Credential::getCredentialUid)
                .isEqualTo(uid);
    }
}
