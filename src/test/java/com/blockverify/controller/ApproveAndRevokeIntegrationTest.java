package com.blockverify.controller;

import com.blockverify.blockchain.BlockchainService;
import com.blockverify.blockchain.MockBlockchainService;
import com.blockverify.blockchain.OnChainVerificationResult;
import com.blockverify.config.StorageProperties;
import com.blockverify.dto.CreateInstituteRequest;
import com.blockverify.dto.LoginRequest;
import com.blockverify.dto.RegisterRequest;
import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialStatus;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.RequestStatus;
import com.blockverify.entity.Role;
import com.blockverify.exception.BlockchainException;
import com.blockverify.repository.CredentialRepository;
import com.blockverify.repository.DocumentRequestRepository;
import com.blockverify.repository.InstituteRepository;
import com.blockverify.repository.UserRepository;
import com.blockverify.util.HashService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApproveAndRevokeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CredentialRepository credentialRepository;

    @Autowired
    private DocumentRequestRepository documentRequestRepository;

    @Autowired
    private InstituteRepository instituteRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HashService hashService;

    @Autowired
    private StorageProperties storageProperties;

    @MockitoSpyBean
    private BlockchainService blockchainService;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        reset(blockchainService);
        if (blockchainService instanceof MockBlockchainService mock) {
            mock.reset();
        }
        cleanDatabaseAndFiles();

        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("admin@blockverify.com", "TestAdminPassword123!"))))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = readToken(adminLogin);
    }

    @AfterEach
    void tearDown() throws Exception {
        reset(blockchainService);
        cleanDatabaseAndFiles();
    }

    @Test
    void approveIssuesPdfQrHashOnChainAndRevokeMarksRevokedWithOwnershipChecks() throws Exception {
        long instAId = createAuthorizedInstitute("Nagpur University", "NGPA", "insta@edu.in");
        createAuthorizedInstitute("Other University", "INSTB", "instb@edu.in");
        String instAToken = login("insta@edu.in", "InstPass123!");
        String instBToken = login("instb@edu.in", "InstPass123!");

        String studentToken = registerStudent("Ramesh Kumar", "ramesh.ar@student.edu");
        long requestId = submitProofRequest(studentToken, instAId);

        // Other institute cannot approve Institute A's request
        mockMvc.perform(post("/api/institute/requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instBToken))
                .andExpect(status().isForbidden());

        // Institute A approves -> generates UID, QR, PDF with QR, SHA-256, calls issueCredential
        MvcResult approveResult = mockMvc.perform(post("/api/institute/requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialUid").isNotEmpty())
                .andExpect(jsonPath("$.docHash").isNotEmpty())
                .andExpect(jsonPath("$.txHash").isNotEmpty())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.pdfPath").doesNotExist())
                .andReturn();

        JsonNode credJson = objectMapper.readTree(approveResult.getResponse().getContentAsString());
        long credentialId = credJson.get("id").asLong();
        String docHash = credJson.get("docHash").asText();

        DocumentRequest updatedReq = documentRequestRepository.findById(requestId).orElseThrow();
        assertThat(updatedReq.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(updatedReq.getReviewedAt()).isNotNull();

        Credential savedCred = credentialRepository.findById(credentialId).orElseThrow();
        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        Path pdfFile = uploadRoot.resolve(savedCred.getPdfPath());
        Path qrFile = uploadRoot.resolve(savedCred.getQrPath());
        assertThat(Files.exists(pdfFile)).isTrue();
        assertThat(Files.exists(qrFile)).isTrue();

        // Final PDF bytes on disk match stored SHA-256 and on-chain state
        byte[] diskPdfBytes = Files.readAllBytes(pdfFile);
        assertThat(hashService.sha256Hex(diskPdfBytes)).isEqualTo(docHash);

        OnChainVerificationResult chainState = blockchainService.verifyCredential(docHash);
        assertThat(chainState.exists()).isTrue();
        assertThat(chainState.revoked()).isFalse();

        // Re-approving returns 409 Conflict
        mockMvc.perform(post("/api/institute/requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isConflict());

        // Other institute cannot revoke Institute A's credential
        mockMvc.perform(post("/api/institute/credentials/" + credentialId + "/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instBToken))
                .andExpect(status().isForbidden());

        // Institute A lists and revokes credential
        mockMvc.perform(get("/api/institute/credentials")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/api/institute/credentials/" + credentialId + "/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.revokeTxHash").isNotEmpty())
                .andExpect(jsonPath("$.revokedAt").isNotEmpty());

        assertThat(blockchainService.verifyCredential(docHash).revoked()).isTrue();

        // Re-revoking returns 409 Conflict
        mockMvc.perform(post("/api/institute/credentials/" + credentialId + "/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isConflict());
    }

    @Test
    void approveAndRevokeRollBackCleanlyWhenBlockchainFails() throws Exception {
        long instId = createAuthorizedInstitute("Pune University", "PUNR", "pune@edu.in");
        String instToken = login("pune@edu.in", "InstPass123!");
        String studentToken = registerStudent("Priya Sharma", "priya.rb@student.edu");
        long requestId = submitProofRequest(studentToken, instId);

        // Simulate blockchain failure on issueCredential
        doThrow(new BlockchainException("RPC timeout during issueCredential"))
                .when(blockchainService).issueCredential(anyString(), anyString());

        mockMvc.perform(post("/api/institute/requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instToken))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.message").value("RPC timeout during issueCredential"));

        // Atomicity check: no credentials row, request stays PENDING, no generated files on disk
        assertThat(credentialRepository.count()).isZero();
        DocumentRequest stillPending = documentRequestRepository.findById(requestId).orElseThrow();
        assertThat(stillPending.getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(stillPending.getReviewedAt()).isNull();

        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        assertThat(Files.exists(uploadRoot.resolve("credentials"))).isFalse();
        assertThat(Files.exists(uploadRoot.resolve("qrs"))).isFalse();

        // Now allow approve to succeed, then fail revoke
        reset(blockchainService);
        MvcResult approveOk = mockMvc.perform(post("/api/institute/requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instToken))
                .andExpect(status().isOk())
                .andReturn();
        long credentialId = objectMapper.readTree(approveOk.getResponse().getContentAsString()).get("id").asLong();

        doThrow(new BlockchainException("Insufficient gas for revokeCredential"))
                .when(blockchainService).revokeCredential(anyString(), anyString());

        mockMvc.perform(post("/api/institute/credentials/" + credentialId + "/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instToken))
                .andExpect(status().isBadGateway());

        Credential stillValid = credentialRepository.findById(credentialId).orElseThrow();
        assertThat(stillValid.getStatus()).isEqualTo(CredentialStatus.VALID);
        assertThat(stillValid.getRevokeTxHash()).isNull();
        assertThat(stillValid.getRevokedAt()).isNull();
    }

    private long createAuthorizedInstitute(String name, String code, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/admin/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateInstituteRequest(
                                name, code, null, email, "InstPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(post("/api/admin/institutes/" + id + "/authorize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        return id;
    }

    private String registerStudent(String fullName, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(fullName, email, "StudentPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        return readToken(res);
    }

    private long submitProofRequest(String studentToken, long instituteId) throws Exception {
        MockMultipartFile pdfFile = new MockMultipartFile(
                "files", "proof.pdf", "application/pdf", "%PDF-1.4\nproof".getBytes());
        MvcResult res = mockMvc.perform(multipart("/api/student/requests")
                        .file(pdfFile)
                        .param("instituteId", String.valueOf(instituteId))
                        .param("credentialType", "DEGREE")
                        .param("enrollmentNo", "EN2026999")
                        .param("degreeName", "B.Tech Computer Science")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private String login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return readToken(res);
    }

    private String readToken(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private void cleanDatabaseAndFiles() throws Exception {
        credentialRepository.deleteAll();
        documentRequestRepository.deleteAll();
        instituteRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(u -> u.getRole() != Role.ADMIN)
                .forEach(userRepository::delete);

        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        if (Files.exists(uploadRoot)) {
            try (Stream<Path> walk = Files.walk(uploadRoot)) {
                walk.sorted(Comparator.reverseOrder())
                        .filter(p -> !p.equals(uploadRoot))
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (Exception ignored) {
                            }
                        });
            }
        }
    }
}
