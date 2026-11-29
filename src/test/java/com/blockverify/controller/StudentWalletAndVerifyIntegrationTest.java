package com.blockverify.controller;

import com.blockverify.blockchain.MockBlockchainService;
import com.blockverify.config.StorageProperties;
import com.blockverify.dto.CreateInstituteRequest;
import com.blockverify.dto.LoginRequest;
import com.blockverify.dto.RegisterRequest;
import com.blockverify.entity.Role;
import com.blockverify.repository.CredentialRepository;
import com.blockverify.repository.DocumentRequestRepository;
import com.blockverify.repository.InstituteRepository;
import com.blockverify.repository.UserRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudentWalletAndVerifyIntegrationTest {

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
    private MockBlockchainService mockBlockchainService;

    @Autowired
    private StorageProperties storageProperties;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        mockBlockchainService.reset();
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
        mockBlockchainService.reset();
        cleanDatabaseAndFiles();
    }

    @Test
    void fullDemoFlowWalletDownloadsAndPublicVerificationValidTamperedRevoked() throws Exception {
        // 1. Admin creates and authorizes an institute
        long instId = createAuthorizedInstitute("Nagpur University", "NGPV", "verify-inst@edu.in");
        String instToken = login("verify-inst@edu.in", "InstPass123!");

        // 2. Students register and student 1 uploads documents
        String student1Token = registerStudent("Ramesh Kumar", "ramesh.wallet@student.edu");
        String student2Token = registerStudent("Other Student", "other.wallet@student.edu");

        MockMultipartFile proofPdf = new MockMultipartFile(
                "files", "proof.pdf", "application/pdf", "%PDF-1.4\nproof".getBytes());
        MvcResult uploadRes = mockMvc.perform(multipart("/api/student/requests")
                        .file(proofPdf)
                        .param("instituteId", String.valueOf(instId))
                        .param("credentialType", "DEGREE")
                        .param("enrollmentNo", "EN2026555")
                        .param("degreeName", "B.Tech Computer Science")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isCreated())
                .andReturn();
        long requestId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Institute approves
        mockMvc.perform(post("/api/institute/requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instToken))
                .andExpect(status().isOk());

        // 4. Student 1 lists credentials and downloads PDF + QR
        MvcResult listCreds = mockMvc.perform(get("/api/student/credentials")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn();
        JsonNode credNode = objectMapper.readTree(listCreds.getResponse().getContentAsString()).get(0);
        long credId = credNode.get("id").asLong();
        String uid = credNode.get("credentialUid").asText();

        byte[] verifiedPdfBytes = mockMvc.perform(get("/api/student/credentials/" + credId + "/pdf")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(verifiedPdfBytes).startsWith("%PDF-".getBytes());

        byte[] qrBytes = mockMvc.perform(get("/api/student/credentials/" + credId + "/qr")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(qrBytes).isNotEmpty();

        // Student 2 cannot download Student 1's PDF or QR
        mockMvc.perform(get("/api/student/credentials/" + credId + "/pdf")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/student/credentials/" + credId + "/qr")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student2Token))
                .andExpect(status().isForbidden());

        // 5. Public verify by UID -> VALID
        mockMvc.perform(get("/api/verify/uid/" + uid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.studentName").value("Ramesh Kumar"))
                .andExpect(jsonPath("$.degreeName").value("B.Tech Computer Science"))
                .andExpect(jsonPath("$.instituteName").value("Nagpur University"))
                .andExpect(jsonPath("$.txHash").isNotEmpty());

        // Public verify by PDF upload -> VALID
        mockMvc.perform(multipart("/api/verify/upload")
                        .file(new MockMultipartFile("file", "degree.pdf", "application/pdf", verifiedPdfBytes)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.studentName").value("Ramesh Kumar"));

        // 6. Tamper one byte in the PDF -> TAMPERED (no personal data leaked)
        byte[] tamperedPdf = verifiedPdfBytes.clone();
        tamperedPdf[tamperedPdf.length / 2] ^= 0x01;
        mockMvc.perform(multipart("/api/verify/upload")
                        .file(new MockMultipartFile("file", "tampered.pdf", "application/pdf", tamperedPdf)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TAMPERED"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.studentName").doesNotExist())
                .andExpect(jsonPath("$.degreeName").doesNotExist())
                .andExpect(jsonPath("$.txHash").doesNotExist());

        // Unknown UID -> TAMPERED (no personal data)
        mockMvc.perform(get("/api/verify/uid/" + UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TAMPERED"))
                .andExpect(jsonPath("$.studentName").doesNotExist());

        // 7. Institute revokes -> verify by UID & upload both return REVOKED
        mockMvc.perform(post("/api/institute/credentials/" + credId + "/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/verify/uid/" + uid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.studentName").value("Ramesh Kumar"));

        mockMvc.perform(multipart("/api/verify/upload")
                        .file(new MockMultipartFile("file", "degree.pdf", "application/pdf", verifiedPdfBytes)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));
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
