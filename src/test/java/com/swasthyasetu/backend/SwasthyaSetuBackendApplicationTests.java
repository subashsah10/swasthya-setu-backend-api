package com.swasthyasetu.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:swasthya-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "app.analytics.include-demo-default=false",
        "CORS_ALLOWED_ORIGINS=https://frontend.example.com",
        "CORS_ALLOWED_ORIGIN_PATTERNS=https://*.vercel.app"
})
@AutoConfigureMockMvc
class SwasthyaSetuBackendApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void contextLoads() {
    }

    @Test
    void healthEndpointIsPublicAndReturnsUp() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"UP\"}"));
    }

    @Test
    void corsAllowsConfiguredVercelPreviewOrigins() throws Exception {
        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://preview-branch.vercel.app")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Access-Control-Allow-Origin",
                        "https://preview-branch.vercel.app"
                ));
    }

    @Test
    void corsAllowsConfiguredProductionOrigin() throws Exception {
        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://frontend.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Access-Control-Allow-Origin",
                        "https://frontend.example.com"
                ));
    }

    @Test
    void corsRejectsUnconfiguredOrigins() throws Exception {
        mockMvc.perform(options("/api/health")
                        .header("Origin", "https://unrelated.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void analyticsSummaryDefaultsToExcludingDemoData() throws Exception {
        mockMvc.perform(get("/api/analytics/summary"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.demoDataIncluded").value(false));
    }

    @Test
    void v2AnalyticsEndpointsArePublic() throws Exception {
        mockMvc.perform(get("/api/v2/analytics/localities"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v2/analytics/summary"))
                .andExpect(status().isOk());
    }

    @Test
    void errorDispatchIsNotMaskedAsUnauthorized() throws Exception {
        mockMvc.perform(get("/error"))
                .andExpect(result ->
                        org.junit.jupiter.api.Assertions.assertNotEquals(
                                401,
                                result.getResponse().getStatus()
                        ));
    }

    @Test
    void publicRuleGroupAllowsHealthAndAnalytics() throws Exception {
        mockMvc.perform(get("/api/health")).andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/summary")).andExpect(status().isOk());
        mockMvc.perform(get("/api/resources")).andExpect(status().isOk());
        mockMvc.perform(get("/api/camps")).andExpect(status().isOk());
    }

    @Test
    void ngoOrAdminRuleGroupAllowsSurveyAdminAndCsvExport() throws Exception {
        String ngoToken = login("ngo@swasthyasetu.org", "admin123");
        mockMvc.perform(get("/api/surveys")
                        .header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/export/csv")
                        .header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isOk());
    }

    @Test
    void adminRuleGroupAllowsAdminOnlyForAdmin() throws Exception {
        String adminToken = login("admin@swasthyasetu.org", "admin123");
        mockMvc.perform(get("/api/admin/surveys")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        String ngoToken = login("ngo@swasthyasetu.org", "admin123");
        mockMvc.perform(get("/api/admin/surveys")
                        .header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void anythingElseRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/resources")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        return body.get("token").textValue();
    }

}
