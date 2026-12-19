package com.swasthyasetu.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cors-empty-patterns-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "CORS_ALLOWED_ORIGINS=https://frontend.example.com",
        "CORS_ALLOWED_ORIGIN_PATTERNS="
})
@AutoConfigureMockMvc
class CorsConfigurationEmptyPatternsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CorsConfigurationSource corsConfigurationSource;

    @Test
    void securityCorsSourceUsesConfiguredCorsValues() {
        org.springframework.web.cors.CorsConfiguration configuration =
                corsConfigurationSource.getCorsConfiguration(
                        new org.springframework.mock.web.MockHttpServletRequest("OPTIONS", "/api/health")
                );

        assertEquals(
                java.util.List.of("https://frontend.example.com"),
                configuration.getAllowedOrigins()
        );
        assertTrue(configuration.getAllowedOriginPatterns().isEmpty());
        assertEquals(
                java.util.List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"),
                configuration.getAllowedMethods()
        );
        assertEquals(
                java.util.List.of("Authorization", "Content-Type", "Accept"),
                configuration.getAllowedHeaders()
        );
        assertEquals(3600L, configuration.getMaxAge());
    }

    @Test
    void emptyPatternsKeepExactOriginsAllowedAndRejectUnconfiguredOrigins() throws Exception {
        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://frontend.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Access-Control-Allow-Origin",
                        "https://frontend.example.com"
                ));

        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://preview-branch.vercel.app")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}
