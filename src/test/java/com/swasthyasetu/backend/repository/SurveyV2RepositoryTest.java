package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.CareOutcome;
import com.swasthyasetu.backend.SurveyEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:v2-survey-query-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "app.cors.allowed-origins=http://localhost:5173",
        "spring.flyway.enabled=false"
})
class SurveyV2RepositoryTest {

    @Autowired
    private SurveyRepository surveyRepository;

    @BeforeEach
    void seed() {
        surveyRepository.deleteAll();
        surveyRepository.saveAll(List.of(
                survey("range-1", Instant.parse("2026-01-01T00:00:00Z"), false),
                survey("range-2", Instant.parse("2026-01-15T00:00:00Z"), false),
                survey("range-3", Instant.parse("2026-02-01T00:00:00Z"), false)
        ));
    }

    @Test
    void dispatchesNullAndOneSidedAndBoundedRanges() {
        Instant from = Instant.parse("2026-01-10T00:00:00Z");
        Instant to = Instant.parse("2026-01-20T00:00:00Z");

        assertEquals(3, surveyRepository.findV2Surveys(null, null, false).size());
        assertEquals(2, surveyRepository.findV2Surveys(from, null, false).size());
        assertEquals(2, surveyRepository.findV2Surveys(null, to, false).size());
        assertEquals(1, surveyRepository.findV2Surveys(from, to, false).size());
    }

    private static SurveyEntity survey(String ref, Instant createdAt, boolean demoData) {
        SurveyEntity survey = new SurveyEntity();
        survey.setSubmissionRef(ref);
        survey.setSchemaVersion(2);
        survey.setNeededCare(true);
        survey.setCareOutcome(CareOutcome.NOT_RECEIVED);
        survey.setCreatedAt(createdAt);
        survey.setReviewStatus("APPROVED");
        survey.setDemoData(demoData);
        survey.setLocality("Avalahalli");
        survey.setProblem("Household healthcare need");
        return survey;
    }
}
