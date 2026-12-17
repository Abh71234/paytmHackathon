package com.paytm.kavach;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "kavach.rate-limit.requests-per-minute=2")
@AutoConfigureMockMvc
class RateLimitTests {

    private static final String BODY = """
            {"inputType":"SMS","textContent":"hello","language":"en","dpdpConsentGranted":true}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void limitsAnalysisRequestsPerClientButNotOtherEndpoints() throws Exception {
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/scam/analyze").header("X-Forwarded-For", "203.0.113.7")
                            .contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/scam/analyze").header("X-Forwarded-For", "203.0.113.7")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error").exists());

        // A different client is unaffected, and read-only endpoints are never limited.
        mockMvc.perform(post("/api/v1/scam/analyze").header("X-Forwarded-For", "198.51.100.9")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/health").header("X-Forwarded-For", "203.0.113.7"))
                .andExpect(status().isOk());
    }
}
