package com.blockverify.controller;

import com.blockverify.config.StorageProperties;
import com.blockverify.dto.CreateInstituteRequest;
import com.blockverify.dto.LoginRequest;
import com.blockverify.dto.RegisterRequest;
import com.blockverify.dto.RejectRequest;
import com.blockverify.entity.DocumentRequest;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InstituteReviewIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DocumentRequestRepository documentRequestRepository;

    @Autowired
    private StorageProperties storageProperties;

    private String adminToken;
    private String studentToken;

    @BeforeEach
    void setUp() throws Exception {
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("admin@blockverify.com", "TestAdminPassword123!"))))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = readToken(adminLogin);

        MvcResult studentReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Ramesh Kumar", "ramesh.review@student.edu", "StudentPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        studentToken = readToken(studentReg);
    }

    @Test
    void instituteListsDownloadsAndRejectsOwnRequestsAndCannotAccessAnotherInstitutesRequests() throws Exception {
        long instAId = createAuthorizedInstitute("Institute A", "INSTA", "a@inst.edu");
        createAuthorizedInstitute("Institute B", "INSTB", "b@inst.edu");

        String instAToken = login("a@inst.edu", "InstPass123!");
        String instBToken = login("b@inst.edu", "InstPass123!");

        byte[] pdfBytes = "%PDF-1.4\nproof-document".getBytes();
        byte[] pngBytes = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0x01, 0x02};

        MockMultipartFile pdfFile = new MockMultipartFile("files", "degree.pdf", "application/pdf", pdfBytes);
        MockMultipartFile pngFile = new MockMultipartFile("files", "marksheet.png", "image/png", pngBytes);

        MvcResult uploadResult = mockMvc.perform(multipart("/api/student/requests")
                        .file(pdfFile)
                        .file(pngFile)
                        .param("instituteId", String.valueOf(instAId))
                        .param("credentialType", "DEGREE")
                        .param("enrollmentNo", "EN2026100")
                        .param("degreeName", "B.Tech Computer Science")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isCreated())
                .andReturn();

        long requestId = objectMapper.readTree(uploadResult.getResponse().getContentAsString()).get("id").asLong();

        // Institute A sees the pending request
        mockMvc.perform(get("/api/institute/requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(requestId))
                .andExpect(jsonPath("$[0].studentName").value("Ramesh Kumar"))
                .andExpect(jsonPath("$[0].fileCount").value(2))
                .andExpect(jsonPath("$[0].filePath").doesNotExist());

        // Institute B sees nothing
        mockMvc.perform(get("/api/institute/requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Ownership enforcement: Institute B cannot download or reject Institute A's request
        mockMvc.perform(get("/api/institute/requests/" + requestId + "/documents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instBToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/api/institute/requests/" + requestId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RejectRequest("Not yours"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Institute A downloads both proof files
        MvcResult dl0 = mockMvc.perform(get("/api/institute/requests/" + requestId + "/documents?index=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString(".pdf")))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        assertThat(dl0.getResponse().getContentAsByteArray()).isEqualTo(pdfBytes);

        MvcResult dl1 = mockMvc.perform(get("/api/institute/requests/" + requestId + "/documents?index=1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn();
        assertThat(dl1.getResponse().getContentAsByteArray()).isEqualTo(pngBytes);

        // Blank reject reason fails validation with 400
        mockMvc.perform(post("/api/institute/requests/" + requestId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RejectRequest("   "))))
                .andExpect(status().isBadRequest());

        // Institute A rejects with reason
        mockMvc.perform(post("/api/institute/requests/" + requestId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RejectRequest("Enrollment number mismatch"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("Enrollment number mismatch"))
                .andExpect(jsonPath("$.reviewedAt").isNotEmpty());

        // Pending list is now empty for Institute A
        mockMvc.perform(get("/api/institute/requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Re-rejecting returns 409 Conflict
        mockMvc.perform(post("/api/institute/requests/" + requestId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RejectRequest("Duplicate reject"))))
                .andExpect(status().isConflict());

        // Student sees REJECTED status and reason
        mockMvc.perform(get("/api/student/requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].rejectReason").value("Enrollment number mismatch"));

        // Clean up uploaded test files
        DocumentRequest saved = documentRequestRepository.findById(requestId).orElseThrow();
        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        for (String rel : saved.getFilePath().split(",")) {
            Files.deleteIfExists(uploadRoot.resolve(rel));
        }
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
}
