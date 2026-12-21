package com.swasthyasetu.backend;

import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Set;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:need-analytics-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "app.analytics.include-demo-default=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class NeedAnalyticsControllerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SurveyRepository surveyRepository;

    @Autowired
    private LocalityRepository localityRepository;

    @BeforeEach
    void seed() {
        surveyRepository.deleteAll();
        localityRepository.deleteAll();

        LocalityEntity avalahalli = locality("Avalahalli");
        avalahalli.setCatchmentRadiusKm(4.5);
        localityRepository.save(avalahalli);
        localityRepository.save(locality("Kengeri"));

        for (int i = 0; i < 5; i++) {
            SurveyEntity survey = survey("Avalahalli", false);
            survey.setSubmissionRef("REAL-" + i);
            surveyRepository.save(survey);
        }
    }

    @Test
    void localitiesAreOrderedWithInsufficientDataLast() throws Exception {
        mockMvc.perform(get("/api/v2/analytics/localities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Avalahalli"))
                .andExpect(jsonPath("$[0].catchmentRadiusKm").value(4.5))
                .andExpect(jsonPath("$[1].name").value("Kengeri"))
                .andExpect(jsonPath("$[1].catchmentRadiusKm").value(nullValue()))
                .andExpect(jsonPath("$[1].need.status").value("INSUFFICIENT_DATA"));
    }

    @Test
    void insufficientDataIsReturnedForLocalityWithNoSurveys() throws Exception {
        mockMvc.perform(get("/api/v2/analytics/localities/Kengeri"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catchmentRadiusKm").value(nullValue()))
                .andExpect(jsonPath("$.need.status").value("INSUFFICIENT_DATA"));
    }

    @Test
    void summaryIncludesIsoGeneratedAtTimestamp() throws Exception {
        var result = mockMvc.perform(get("/api/v2/analytics/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedAt").isNotEmpty())
                .andReturn();
        Instant.parse(objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .get("generatedAt").textValue());
    }

    @Test
    void localityDetailsExposeConfiguredCatchmentRadius() throws Exception {
        mockMvc.perform(get("/api/v2/analytics/localities/Avalahalli"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catchmentRadiusKm").value(4.5));
    }

    @Test
    void demoDataIsExcludedByDefault() throws Exception {
        for (int i = 0; i < 5; i++) {
            SurveyEntity survey = survey("Avalahalli", true);
            survey.setSubmissionRef("DEMO-" + i);
            surveyRepository.save(survey);
        }

        mockMvc.perform(get("/api/v2/analytics/localities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].need.count").value(5));
        mockMvc.perform(get("/api/v2/analytics/localities").param("includeDemo", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].need.count").value(10));
    }

    @Test
    void summaryHidesCityWideRateAndBarrierUntilOneNeededCareResponse() throws Exception {
        for (int responseCount : new int[]{0, 1, 5}) {
            surveyRepository.deleteAll();
            for (int i = 0; i < responseCount; i++) {
                SurveyEntity survey = survey("Avalahalli", false);
                survey.setSubmissionRef("SUMMARY-" + responseCount + "-" + i);
                surveyRepository.save(survey);
            }

            var result = mockMvc.perform(get("/api/v2/analytics/summary"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.responseCount").value(responseCount))
                    .andReturn();
            String expectedStatus = responseCount < 1 ? "INSUFFICIENT_DATA" : "OK";
            var summary = objectMapper.readTree(result.getResponse().getContentAsByteArray());
            assertEquals(expectedStatus, summary.get("cityWideStatus").textValue());
            if (responseCount < 1) {
                assertTrue(summary.get("cityWideRate").isNull());
                assertTrue(summary.get("topBarrier").isNull());
            } else {
                assertEquals(1.0, summary.get("cityWideRate").doubleValue());
                assertEquals("COST", summary.get("topBarrier").textValue());
                assertEquals(1L, summary.get("insufficientDataLocalities").longValue());
            }
        }
    }

    @Test
    void localityMatchingTrimsWhitespaceAndIgnoresCase() throws Exception {
        surveyRepository.deleteAll();
        SurveyEntity survey = survey("  aVaLaHaLlI  ", false);
        survey.setSubmissionRef("TRIMMED-LOCALITY");
        surveyRepository.save(survey);

        mockMvc.perform(get("/api/v2/analytics/localities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Avalahalli"))
                .andExpect(jsonPath("$[0].need.status").value("OK"))
                .andExpect(jsonPath("$[0].need.count").value(1));
    }

    private static LocalityEntity locality(String name) {
        LocalityEntity locality = new LocalityEntity();
        locality.setName(name);
        locality.setActive(true);
        locality.setDemoData(false);
        return locality;
    }

    private static SurveyEntity survey(String locality, boolean demo) {
        SurveyEntity survey = new SurveyEntity();
        survey.setLocality(locality);
        survey.setSchemaVersion(2);
        survey.setNeededCare(true);
        survey.setCareOutcome(CareOutcome.NOT_RECEIVED);
        survey.setBarriers(Set.of(Barrier.COST));
        survey.setTravelMinutes(30);
        survey.setCreatedAt(Instant.now());
        survey.setReviewStatus("APPROVED");
        survey.setDemoData(demo);
        return survey;
    }
}
