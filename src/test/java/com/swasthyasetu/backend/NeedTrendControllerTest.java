package com.swasthyasetu.backend;

import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:trend-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "app.analytics.include-demo-default=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class NeedTrendControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NeedSnapshotRepository snapshotRepository;

    @Autowired
    private LocalityRepository localityRepository;

    @Autowired
    private AuthService authService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void seed() {
        snapshotRepository.deleteAll();
        localityRepository.deleteAll();
        for (String name : List.of("Avalahalli", "Kengeri", "Whitefield")) {
            LocalityEntity locality = new LocalityEntity();
            locality.setName(name);
            locality.setActive(true);
            localityRepository.save(locality);
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        NeedSnapshotEntity snapshot = snapshot(today, 0.4);
        snapshotRepository.save(snapshot);
        NeedSnapshotEntity previous = snapshot(today.minusWeeks(4), 0.35);
        snapshotRepository.save(previous);
        NeedSnapshotEntity demoSnapshot = snapshot(LocalDate.now(), 0.8);
        demoSnapshot.setDemoData(true);
        snapshotRepository.save(demoSnapshot);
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
    void allTrendsReturnsEveryActiveLocalityInAscendingDateOrder() throws Exception {
        var result = mockMvc.perform(get("/api/v2/analytics/trends"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeks").value(12))
                .andExpect(jsonPath("$.generatedAt").isNotEmpty())
                .andExpect(jsonPath("$.localities").isArray())
                .andReturn();
        var response = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        Instant.parse(response.get("generatedAt").textValue());
        assertEquals(3, response.get("localities").size());

        var avalahalli = StreamSupport.stream(response.get("localities").spliterator(), false)
                .filter(item -> "Avalahalli".equals(item.get("locality").textValue()))
                .findFirst()
                .orElseThrow();
        assertEquals(2, avalahalli.get("series").size());
        assertTrue(
                avalahalli.get("series").get(0).get("date").textValue()
                        .compareTo(avalahalli.get("series").get(1).get("date").textValue()) < 0);
        assertEquals(0.05,
                avalahalli.get("change4w").doubleValue(), 0.0001);
        assertEquals(5,
                avalahalli.get("series").get(1).get("responseCount").intValue());

        var kengeri = StreamSupport.stream(response.get("localities").spliterator(), false)
                .filter(item -> "Kengeri".equals(item.get("locality").textValue()))
                .findFirst()
                .orElseThrow();
        assertTrue(kengeri.get("series").isArray());
        assertEquals(0, kengeri.get("series").size());
    }

    @Test
    void allTrendsAppliesDemoFilterAndWeeksBounds() throws Exception {
        mockMvc.perform(get("/api/v2/analytics/trends").param("weeks", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v2/analytics/trends").param("weeks", "27"))
                .andExpect(status().isBadRequest());

        var result = mockMvc.perform(get("/api/v2/analytics/trends")
                        .param("weeks", "8")
                        .param("includeDemo", "true"))
                .andExpect(status().isOk())
                .andReturn();
        var localities = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .get("localities");
        var avalahalli = StreamSupport.stream(localities.spliterator(), false)
                .filter(item -> "Avalahalli".equals(item.get("locality").textValue()))
                .findFirst()
                .orElseThrow();
        assertEquals(0.8,
                avalahalli.get("series").get(0).get("smoothedRate").doubleValue());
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
