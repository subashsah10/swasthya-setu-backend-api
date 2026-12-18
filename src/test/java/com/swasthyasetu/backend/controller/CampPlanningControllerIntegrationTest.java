package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;
import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:camp-planning-controller;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "app.analytics.include-demo-default=false"
})
@AutoConfigureMockMvc
class CampPlanningControllerIntegrationTest {

    private static final String LOCALITY_NAME = "Camp Planning API Test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private LocalityRepository localityRepository;

    @Autowired
    private SurveyRepository surveyRepository;

    @Autowired
    private HealthcareResourceRepository resourceRepository;

    @Autowired
    private HealthCampRepository campRepository;

    @BeforeEach
    void seedPlanningData() {
        surveyRepository.findAll().stream()
                .filter(survey -> LOCALITY_NAME.equalsIgnoreCase(survey.getLocality()))
                .forEach(surveyRepository::delete);
        resourceRepository.findAll().stream()
                .filter(resource -> LOCALITY_NAME.equalsIgnoreCase(resource.getLocality()))
                .forEach(resourceRepository::delete);
        campRepository.findAll().stream()
                .filter(camp -> LOCALITY_NAME.equalsIgnoreCase(camp.getLocality()))
                .forEach(campRepository::delete);
        localityRepository.findByNameIgnoreCase(LOCALITY_NAME)
                .ifPresent(localityRepository::delete);

        LocalityEntity locality = new LocalityEntity();
        locality.setName(LOCALITY_NAME);
        locality.setLatitude(0.0);
        locality.setLongitude(0.0);
        locality.setPopulation(12000);
        locality.setPopulationYear(2011);
        locality.setActive(true);
        localityRepository.save(locality);

        HealthcareResourceEntity facility = new HealthcareResourceEntity();
        facility.setName("Verified planning test facility");
        facility.setLocality(LOCALITY_NAME);
        facility.setLatitude(0.0);
        facility.setLongitude(1.0);
        facility.setVerified(true);
        facility.setActive(true);
        facility.setDemoData(false);
        resourceRepository.save(facility);

        for (int i = 0; i < 5; i++) {
            SurveyEntity survey = new SurveyEntity();
            survey.setLocality(LOCALITY_NAME);
            survey.setSchemaVersion(2);
            survey.setNeededCare(true);
            survey.setCareOutcome(CareOutcome.NOT_RECEIVED);
            survey.setBarriers(Set.of(Barrier.COST));
            survey.setReviewStatus("APPROVED");
            survey.setDemoData(false);
            survey.setCreatedAt(Instant.now());
            surveyRepository.save(survey);
        }
    }

    @Test
    void ngoAndAdminTokensReceiveRecommendationsAndAssumptionsFromSeededData()
            throws Exception {
        String ngoToken = authService.authenticate("ngo@swasthyasetu.org", "admin123")
                .orElseThrow().token();
        String adminToken = authService.authenticate("admin@swasthyasetu.org", "admin123")
                .orElseThrow().token();

        for (String token : new String[]{ngoToken, adminToken}) {
            mockMvc.perform(post("/api/v2/camps/recommendations")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"campsAvailable":3}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recommendations[0].locality")
                            .value(LOCALITY_NAME))
                    .andExpect(jsonPath("$.recommendations[0].campType")
                            .value("FREE_SCREENING"))
                    .andExpect(jsonPath("$.recommendations[0].reasons[0]")
                            .value(containsString("unmet need")))
                    .andExpect(jsonPath("$.assumptions[0]")
                            .value(containsString("Haversine")))
                    .andExpect(jsonPath("$.assumptions[1]")
                            .value(containsString("Population is unknown for")))
                    .andExpect(jsonPath("$.assumptions[4]")
                            .value(containsString("approximate census estimates")))
                    .andExpect(jsonPath("$.nonCampNeeds").isArray());
        }
    }
}
