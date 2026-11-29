package com.blockverify.controller;

import com.blockverify.blockchain.MockBlockchainService;
import com.blockverify.dto.CreateInstituteRequest;
import com.blockverify.dto.LoginRequest;
import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialStatus;
import com.blockverify.entity.CredentialType;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.Institute;
import com.blockverify.entity.RequestStatus;
import com.blockverify.entity.Role;
import com.blockverify.entity.User;
import com.blockverify.repository.CredentialRepository;
import com.blockverify.repository.DocumentRequestRepository;
import com.blockverify.repository.InstituteRepository;
import com.blockverify.repository.UserRepository;
import com.blockverify.util.CryptoUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.Credentials;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InstituteRepository instituteRepository;

    @Autowired
    private DocumentRequestRepository documentRequestRepository;

    @Autowired
    private CredentialRepository credentialRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CryptoUtil cryptoUtil;

    @Autowired
    private MockBlockchainService mockBlockchainService;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        mockBlockchainService.reset();
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("admin@blockverify.com", "TestAdminPassword123!"))))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void createListAuthorizeAndRemoveUnusedInstitute() throws Exception {
        CreateInstituteRequest request = new CreateInstituteRequest(
                "Nagpur University",
                "ngp01",
                "Nagpur Registrar",
                "registrar@nagpur.edu",
                "InstPass123!"
        );

        MvcResult createdResult = mockMvc.perform(post("/api/admin/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Nagpur University"))
                .andExpect(jsonPath("$.code").value("NGP01"))
                .andExpect(jsonPath("$.email").value("registrar@nagpur.edu"))
                .andExpect(jsonPath("$.authorized").value(false))
                .andExpect(jsonPath("$.encryptedPk").doesNotExist())
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createdResult.getResponse().getContentAsString());
        long instituteId = createdJson.get("id").asLong();
        String walletAddress = createdJson.get("walletAddress").asText();
        assertThat(walletAddress).startsWith("0x").hasSize(42);

        // Verify persisted key is AES-encrypted and matches wallet address
        Institute persisted = instituteRepository.findById(instituteId).orElseThrow();
        assertThat(persisted.getUser().getRole()).isEqualTo(Role.INSTITUTE);
        assertThat(persisted.getEncryptedPk()).isNotBlank();
        String decryptedPk = cryptoUtil.decrypt(persisted.getEncryptedPk());
        assertThat(Credentials.create(decryptedPk).getAddress()).isEqualToIgnoringCase(walletAddress);

        // Newly created institute can authenticate
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("registrar@nagpur.edu", "InstPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("INSTITUTE"));

        // Duplicate code fails with 409
        mockMvc.perform(post("/api/admin/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateInstituteRequest(
                                "Another Uni", "NGP01", null, "other@uni.edu", "InstPass123!"))))
                .andExpect(status().isConflict());

        // List institutes
        mockMvc.perform(get("/api/admin/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("NGP01"));

        // Authorize on-chain
        mockMvc.perform(post("/api/admin/institutes/" + instituteId + "/authorize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorized").value(true))
                .andExpect(jsonPath("$.authorizeTxHash").isNotEmpty());

        assertThat(mockBlockchainService.isInstituteAuthorized(walletAddress)).isTrue();

        // Re-authorizing returns 409
        mockMvc.perform(post("/api/admin/institutes/" + instituteId + "/authorize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // Delete unused institute removes chain auth and DB records
        mockMvc.perform(delete("/api/admin/institutes/" + instituteId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorized").value(false))
                .andExpect(jsonPath("$.deleted").value(true))
                .andExpect(jsonPath("$.txHash").isNotEmpty());

        assertThat(mockBlockchainService.isInstituteAuthorized(walletAddress)).isFalse();
        assertThat(instituteRepository.findById(instituteId)).isEmpty();
    }

    @Test
    void statsEndpointCountsCredentialsAndRemovePreservesInstituteWithRecords() throws Exception {
        User student = userRepository.save(User.builder()
                .fullName("Ramesh Kumar")
                .email("ramesh@student.edu")
                .passwordHash(passwordEncoder.encode("StudentPass123!"))
                .role(Role.STUDENT)
                .build());

        MvcResult created = mockMvc.perform(post("/api/admin/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateInstituteRequest(
                                "Pune University", "PUN01", null, "admin@pune.edu", "InstPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();

        long instituteId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(post("/api/admin/institutes/" + instituteId + "/authorize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        Institute institute = instituteRepository.findById(instituteId).orElseThrow();
        DocumentRequest req1 = documentRequestRepository.save(DocumentRequest.builder()
                .student(student)
                .institute(institute)
                .credentialType(CredentialType.DEGREE)
                .degreeName("B.Tech")
                .filePath("uploads/1.pdf")
                .status(RequestStatus.APPROVED)
                .build());
        DocumentRequest req2 = documentRequestRepository.save(DocumentRequest.builder()
                .student(student)
                .institute(institute)
                .credentialType(CredentialType.DEGREE)
                .degreeName("M.Tech")
                .filePath("uploads/2.pdf")
                .status(RequestStatus.APPROVED)
                .build());

        credentialRepository.save(Credential.builder()
                .credentialUid(UUID.randomUUID().toString())
                .request(req1)
                .student(student)
                .institute(institute)
                .studentName(student.getFullName())
                .degreeName("B.Tech")
                .docHash("1".repeat(64))
                .pdfPath("uploads/c1.pdf")
                .status(CredentialStatus.VALID)
                .build());
        credentialRepository.save(Credential.builder()
                .credentialUid(UUID.randomUUID().toString())
                .request(req2)
                .student(student)
                .institute(institute)
                .studentName(student.getFullName())
                .degreeName("M.Tech")
                .docHash("2".repeat(64))
                .pdfPath("uploads/c2.pdf")
                .status(CredentialStatus.REVOKED)
                .build());

        mockMvc.perform(get("/api/admin/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIssued").value(2))
                .andExpect(jsonPath("$.validCount").value(1))
                .andExpect(jsonPath("$.revokedCount").value(1))
                .andExpect(jsonPath("$.totalInstitutes").value(1))
                .andExpect(jsonPath("$.authorizedInstitutes").value(1));

        // Removing an institute with dependent records deauthorizes & disables instead of violating FKs
        mockMvc.perform(delete("/api/admin/institutes/" + instituteId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorized").value(false))
                .andExpect(jsonPath("$.deleted").value(false))
                .andExpect(jsonPath("$.txHash").isNotEmpty());

        Institute updated = instituteRepository.findById(instituteId).orElseThrow();
        assertThat(updated.getAuthorized()).isFalse();
        assertThat(updated.getUser().getEnabled()).isFalse();
    }
}
