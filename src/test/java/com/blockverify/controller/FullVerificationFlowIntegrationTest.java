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
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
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

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FullVerificationFlowIntegrationTest {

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

    @BeforeEach
    void setUp() throws Exception {
        mockBlockchainService.reset();
        cleanDatabaseAndFiles();
    }

    @AfterEach
    void tearDown() throws Exception {
        mockBlockchainService.reset();
        cleanDatabaseAndFiles();
    }

    @Test
    void fullEndToEndFlowRegisterUploadApproveValidTamperedRevokedAndHardeningChecks() throws Exception {
        // Verify Swagger / OpenAPI spec exposes Bearer JWT scheme
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("BlockVerify API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));

        // Verify CORS preflight allows local frontend origin
        mockMvc.perform(options("/api/verify/uid/sample-uid")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));

        // 1. Admin logs in, creates and authorizes institute
        String adminToken = login("admin@blockverify.com", "TestAdminPassword123!");
        MvcResult createInstRes = mockMvc.perform(post("/api/admin/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateInstituteRequest(
                                "Nagpur University", "NGP12", null, "registrar@nagpur12.edu", "InstPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        long instituteId = objectMapper.readTree(createInstRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/admin/institutes/" + instituteId + "/authorize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorized").value(true));

        // 2. Student registers and uploads proof document
        MvcResult registerRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Ramesh Kumar", "ramesh.e2e@student.edu", "StudentPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        String studentToken = readToken(registerRes);

        MockMultipartFile proofPdf = new MockMultipartFile(
                "files", "marksheet.pdf", "application/pdf", "%PDF-1.4\ne2e-proof".getBytes());
        MvcResult uploadRes = mockMvc.perform(multipart("/api/student/requests")
                        .file(proofPdf)
                        .param("instituteId", String.valueOf(instituteId))
                        .param("credentialType", "DEGREE")
                        .param("enrollmentNo", "EN2026120")
                        .param("degreeName", "B.Tech Computer Science")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isCreated())
                .andReturn();
        long requestId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Institute logs in and approves request
        String instToken = login("registrar@nagpur12.edu", "InstPass123!");
        MvcResult approveRes = mockMvc.perform(post("/api/institute/requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andReturn();

        JsonNode credJson = objectMapper.readTree(approveRes.getResponse().getContentAsString());
        long credentialId = credJson.get("id").asLong();
        String uid = credJson.get("credentialUid").asText();

        // Student downloads PDF & QR; QR decodes to verification URL containing uid
        byte[] pdfBytes = mockMvc.perform(get("/api/student/credentials/" + credentialId + "/pdf")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        byte[] qrBytes = mockMvc.perform(get("/api/student/credentials/" + credentialId + "/qr")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        BufferedImage qrImage = ImageIO.read(new ByteArrayInputStream(qrBytes));
        Result qrDecoded = new MultiFormatReader().decode(
                new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(qrImage))));
        assertThat(qrDecoded.getText()).endsWith("/verify?uid=" + uid);

        // 4. Verify VALID via QR UID and PDF upload
        mockMvc.perform(get("/api/verify/uid/" + uid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.studentName").value("Ramesh Kumar"))
                .andExpect(jsonPath("$.degreeName").value("B.Tech Computer Science"))
                .andExpect(jsonPath("$.instituteName").value("Nagpur University"));

        mockMvc.perform(multipart("/api/verify/upload")
                        .file(new MockMultipartFile("file", "degree.pdf", "application/pdf", pdfBytes)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"));

        // 5. Edit 1 byte in PDF -> verify TAMPERED
        byte[] tamperedPdf = pdfBytes.clone();
        tamperedPdf[tamperedPdf.length - 10] ^= 0x01;
        mockMvc.perform(multipart("/api/verify/upload")
                        .file(new MockMultipartFile("file", "tampered.pdf", "application/pdf", tamperedPdf)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TAMPERED"))
                .andExpect(jsonPath("$.studentName").doesNotExist());

        // 6. Revoke credential -> verify REVOKED
        mockMvc.perform(post("/api/institute/credentials/" + credentialId + "/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));

        mockMvc.perform(get("/api/verify/uid/" + uid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.studentName").value("Ramesh Kumar"));

        mockMvc.perform(multipart("/api/verify/upload")
                        .file(new MockMultipartFile("file", "degree.pdf", "application/pdf", pdfBytes)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));

        // 7. Admin stats reflect 1 issued, 0 valid, 1 revoked
        mockMvc.perform(get("/api/admin/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIssued").value(1))
                .andExpect(jsonPath("$.validCount").value(0))
                .andExpect(jsonPath("$.revokedCount").value(1));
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
