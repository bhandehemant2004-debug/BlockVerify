package com.blockverify.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.rate-limit.verify-per-minute=2")
class RateLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void verifyEndpointsReturn429WhenRateLimitExceeded() throws Exception {
        mockMvc.perform(get("/api/verify/uid/uid-1").header("X-Forwarded-For", "203.0.113.99"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/verify/uid/uid-2").header("X-Forwarded-For", "203.0.113.99"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/verify/uid/uid-3").header("X-Forwarded-For", "203.0.113.99"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }
}
