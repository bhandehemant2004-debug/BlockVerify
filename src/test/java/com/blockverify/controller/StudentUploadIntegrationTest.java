package com.blockverify.controller;

import com.blockverify.config.StorageProperties;
import com.blockverify.dto.CreateInstituteRequest;
import com.blockverify.dto.LoginRequest;
import com.blockverify.dto.RegisterRequest;
import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.RequestStatus;
import com.blockverify.repository.DocumentRequestRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class StudentUploadIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DocumentRequestRepository documentRequestRepository;

    @Autowired
    private StorageProperties storageProperties;

    private String adminToken;
    private String student1Token;
    private String student2Token;

    @BeforeEach
    void setUp() throws Exception {
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("admin@blockverify.com", "TestAdminPassword123!"))))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = readToken(adminLogin);

        student1Token = registerStudent("Ramesh Kumar", "ramesh.s1@student.edu");
        student2Token = registerStudent("Priya Sharma", "priya.s2@student.edu");
    }

    @Test
    void studentListsAuthorizedInstitutesUploadsFilesAndTracksOnlyOwnRequests() throws Exception {
        long authInstId = createInstitute("Nagpur University", "NGP01", "nagpur@edu.in", true);
        long unauthInstId = createInstitute("Pending College", "PND01", "pending@edu.in", false);

        // Only authorized institutes appear
        mockMvc.perform(get("/api/student/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(authInstId))
                .andExpect(jsonPath("$[0].code").value("NGP01"));

        MockMultipartFile pdfFile = new MockMultipartFile(
                "files", "../malicious/marksheet.pdf", "application/pdf", "%PDF-1.5\nhello".getBytes());
        MockMultipartFile pngFile = new MockMultipartFile(
                "files", "id.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0x00});

        // Cannot submit to an unauthorized institute
        mockMvc.perform(multipart("/api/student/requests")
                        .file(pdfFile)
                        .param("instituteId", String.valueOf(unauthInstId))
                        .param("credentialType", "DEGREE")
                        .param("enrollmentNo", "EN001")
                        .param("degreeName", "B.Tech")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isBadRequest());

        // Student 1 submits valid multipart request with 2 files
        MvcResult createResult = mockMvc.perform(multipart("/api/student/requests")
                        .file(pdfFile)
                        .file(pngFile)
                        .param("instituteId", String.valueOf(authInstId))
                        .param("credentialType", "DEGREE")
                        .param("enrollmentNo", "EN2026001")
                        .param("degreeName", "B.Tech Computer Science")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.instituteId").value(authInstId))
                .andExpect(jsonPath("$.credentialType").value("DEGREE"))
                .andExpect(jsonPath("$.fileCount").value(2))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.filePath").doesNotExist())
                .andReturn();

        long requestId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();
        DocumentRequest saved = documentRequestRepository.findById(requestId).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(RequestStatus.PENDING);

        String[] relativePaths = saved.getFilePath().split(",");
        assertThat(relativePaths).hasSize(2);
        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        for (String rel : relativePaths) {
            assertThat(rel).startsWith(saved.getStudent().getId() + "/");
            Path diskFile = uploadRoot.resolve(rel);
            assertThat(Files.exists(diskFile)).isTrue();
            Files.deleteIfExists(diskFile);
        }

        // Student 1 sees their own request
        mockMvc.perform(get("/api/student/requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(requestId));

        // Student 2 sees zero requests (ownership isolation)
        mockMvc.perform(get("/api/student/requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Invalid file type rejected with 400
        MockMultipartFile exeFile = new MockMultipartFile(
                "files", "payload.exe", "application/octet-stream", "MZfake".getBytes());
        mockMvc.perform(multipart("/api/student/requests")
                        .file(exeFile)
                        .param("instituteId", String.valueOf(authInstId))
                        .param("credentialType", "TENTH")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isBadRequest());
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

    private long createInstitute(String name, String code, String email, boolean authorize) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/admin/institutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateInstituteRequest(
                                name, code, null, email, "InstPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
        if (authorize) {
            mockMvc.perform(post("/api/admin/institutes/" + id + "/authorize")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk());
        }
        return id;
    }

    private String readToken(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
