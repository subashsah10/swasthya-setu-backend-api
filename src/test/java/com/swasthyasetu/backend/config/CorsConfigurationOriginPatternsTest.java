package com.swasthyasetu.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cors-origin-patterns-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "CORS_ALLOWED_ORIGINS=https://frontend.example.com",
        "CORS_ALLOWED_ORIGIN_PATTERNS=https://*.vercel.app"
})
@AutoConfigureMockMvc
class CorsConfigurationOriginPatternsTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void originPatternsAllowMatchingPreflightRequestsAndKeepExactOrigins() throws Exception {
        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://preview-branch.vercel.app")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Access-Control-Allow-Origin",
                        "https://preview-branch.vercel.app"
                ));

        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://frontend.example.com")
                        .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Access-Control-Allow-Origin",
                        "https://frontend.example.com"
                ));
    }

    @Test
    void originPatternsRejectUnconfiguredOrigins() throws Exception {
        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://preview.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}
