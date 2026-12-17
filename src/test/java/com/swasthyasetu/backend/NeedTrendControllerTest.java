package com.swasthyasetu.backend;

import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:trend-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class NeedTrendControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NeedSnapshotRepository snapshotRepository;

    @Autowired
    private AuthService authService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void seed() {
        snapshotRepository.deleteAll();
        NeedSnapshotEntity snapshot = snapshot(LocalDate.now().minusWeeks(1), 0.4);
        snapshotRepository.save(snapshot);
    }

    @Test
    void trendReturnsSeriesAndChange() throws Exception {
        mockMvc.perform(get("/api/v2/analytics/localities/Avalahalli/trend")
                        .param("weeks", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series").isArray())
                .andExpect(jsonPath("$..responseCount", hasItem(5)));
    }

    @Test
    void backfillRequiresAdmin() throws Exception {
        mockMvc.perform(post("/api/v2/admin/snapshots/backfill").param("weeks", "12"))
                .andExpect(status().isUnauthorized());

        String ngoToken = login("ngo@swasthyasetu.org", "admin123");
        mockMvc.perform(post("/api/v2/admin/snapshots/backfill")
                        .param("weeks", "12")
                        .header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isForbidden());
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

    private static NeedSnapshotEntity snapshot(LocalDate date, double rate) {
        NeedSnapshotEntity snapshot = new NeedSnapshotEntity();
        snapshot.setLocality("Avalahalli");
        snapshot.setSnapshotDate(date);
        snapshot.setSmoothedRate(rate);
        snapshot.setRawRate(rate);
        snapshot.setEffectiveN(5.0);
        snapshot.setResponseCount(5);
        snapshot.setCiLow(0.2);
        snapshot.setCiHigh(0.6);
        snapshot.setDemoData(false);
        return snapshot;
    }
}
