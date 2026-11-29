package com.blockverify.security;

import com.blockverify.dto.LoginRequest;
import com.blockverify.dto.RegisterRequest;
import com.blockverify.entity.Role;
import com.blockverify.entity.User;
import com.blockverify.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(AuthAndSecurityIntegrationTest.TestProbeController.class)
class AuthAndSecurityIntegrationTest {

    @RestController
    static class TestProbeController {
        @GetMapping("/api/admin/probe")
        public String adminProbe() {
            return "admin-ok";
        }

        @GetMapping("/api/institute/probe")
        public String instituteProbe() {
            return "institute-ok";
        }

        @GetMapping("/api/student/probe")
        public String studentProbe() {
            return "student-ok";
        }

        @GetMapping("/api/verify/probe")
        public String verifyProbe() {
            return "verify-ok";
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void seededAdminCanLoginAndAccessAdminOnlyEndpoints() throws Exception {
        LoginRequest login = new LoginRequest("admin@blockverify.com", "TestAdminPassword123!");
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn();

        String adminToken = readToken(result);

        mockMvc.perform(get("/api/admin/probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/student/probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/api/student/probe"));
    }

    @Test
    void studentRegistrationPersistsBcryptHashAndEnforcesRoleAccess() throws Exception {
        RegisterRequest register = new RegisterRequest("Ramesh Kumar", "ramesh@student.edu", "SecurePass123");
        MvcResult registerResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andReturn();

        User saved = userRepository.findByEmail("ramesh@student.edu").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(saved.getPasswordHash()).isNotEqualTo("SecurePass123");
        assertThat(passwordEncoder.matches("SecurePass123", saved.getPasswordHash())).isTrue();

        String studentToken = readToken(registerResult);

        mockMvc.perform(get("/api/student/probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/institute/probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Duplicate registration returns 409 JSON error
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Email is already registered"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"));
    }

    @Test
    void instituteRoleAccessAndPublicAndErrorResponses() throws Exception {
        userRepository.save(User.builder()
                .fullName("Nagpur University")
                .email("registrar@nagpur.edu")
                .passwordHash(passwordEncoder.encode("InstitutePass123"))
                .role(Role.INSTITUTE)
                .enabled(Boolean.TRUE)
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("registrar@nagpur.edu", "InstitutePass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("INSTITUTE"))
                .andReturn();

        String instituteToken = readToken(loginResult);

        mockMvc.perform(get("/api/institute/probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instituteToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + instituteToken))
                .andExpect(status().isForbidden());

        // Public verify endpoint requires no token
        mockMvc.perform(get("/api/verify/probe"))
                .andExpect(status().isOk());

        // Unauthenticated protected endpoint returns 401 JSON
        mockMvc.perform(get("/api/admin/probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/api/admin/probe"));

        // Invalid login returns 401 JSON
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("registrar@nagpur.edu", "WrongPassword"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        // Invalid DTO fails Bean Validation with 400 JSON
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("", "not-an-email", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.path").value("/api/auth/register"));
    }

    private String readToken(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("token").asText();
    }
}
