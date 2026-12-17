package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.ChgsConfigEntity;
import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.ChgsConfigRepository;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnalyticsServiceTest {

    @Test
    void calculatesWeightedSixFactorScoreAndBand() {
        HealthcareResourceEntity resource = resource(
                "Local Clinic", "PHC", "Avalahalli", true, true
        );
        AnalyticsService service = service(
                List.of(survey(
                        "Avalahalli",
                        "High",
                        "LOW",
                        "MODERATE",
                        "HIGH",
                        "LOW"
                )),
                List.of(locality("Avalahalli")),
                List.of(resource),
                config(3)
        );

        AnalyticsService.LocalityAnalytics result =
                service.getLocalities(true, null, null, null).get(0);

        assertEquals(69, result.chgsScore());
        assertEquals("High reported gap", result.gapBand());
        assertEquals(Map.of(
                "needs", 100,
                "accessibility", 25,
                "affordability", 60,
                "transportation", 100,
                "resourceShortage", 70,
                "awareness", 25
        ), result.factorScores());
    }

    @Test
    void lowConfidenceUsesConfiguredResponseThreshold() {
        List<SurveyEntity> twoSurveys = List.of(
                survey("Yelahanka", "Low", null, null, null, null),
                survey("Yelahanka", "Medium", null, null, null, null)
        );
        AnalyticsService service = service(
                twoSurveys,
                List.of(locality("Yelahanka")),
                List.of(),
                config(3)
        );

        assertTrue(service.getLocalities(true, null, null, null).get(0).lowConfidence());

        twoSurveys = List.of(
                survey("Yelahanka", "Low", null, null, null, null),
                survey("Yelahanka", "Medium", null, null, null, null),
                survey("Yelahanka", "High", null, null, null, null)
        );
        service = service(
                twoSurveys,
                List.of(locality("Yelahanka")),
                List.of(),
                config(3)
        );
        assertFalse(service.getLocalities(true, null, null, null).get(0).lowConfidence());
    }

    @Test
    void validatesWeightTotalAndResponseThreshold() {
        assertTrue(AnalyticsService.hasValidWeights(config(3)));

        ChgsConfigEntity invalidWeights = config(3);
        invalidWeights.setAwarenessWeight(6);
        assertFalse(AnalyticsService.hasValidWeights(invalidWeights));

        ChgsConfigEntity invalidThreshold = config(0);
        assertFalse(AnalyticsService.hasValidWeights(invalidThreshold));
    }

    @Test
    void recommendsOnlyVerifiedActiveResourcesForMatchingLocalityAndCategory() {
        AnalyticsService service = service(
                List.of(survey("Whitefield", "Low", null, null, null, null)),
                List.of(locality("Whitefield")),
                List.of(
                        resource("Matching Pharmacy", "PHARMACY", "Whitefield", true, true),
                        resource("Unverified Pharmacy", "PHARMACY", "Whitefield", false, true),
                        resource("Other Locality Pharmacy", "PHARMACY", "Kengeri", true, true)
                ),
                config(3)
        );

        List<Map<String, Object>> recommendations =
                service.getLocalities(true, null, null, null).get(0).matchedResources();

        assertEquals(1, recommendations.size());
        assertEquals("Matching Pharmacy", recommendations.get(0).get("name"));
    }

    @Test
    void reportsAdminReviewWhenNoVerifiedResourceMatches() {
        AnalyticsService service = service(
                List.of(survey("Kengeri", "Low", null, null, null, null)),
                List.of(locality("Kengeri")),
                List.of(),
                config(3)
        );

        List<Map<String, Object>> recommendations =
                service.getLocalities(true, null, null, null).get(0).matchedResources();

        assertTrue(recommendations.get(0).get("recommendation").toString()
                .contains("flagged for admin review"));
    }

    @Test
    void protectsCsvValuesStartingWithFormulaCharacters() throws Exception {
        Method csvValue = AnalyticsService.class.getDeclaredMethod(
                "csvValue",
                String.class
        );
        csvValue.setAccessible(true);

        assertEquals("\"'=SUM(A1:A2)\"", csvValue.invoke(null, "=SUM(A1:A2)"));
        assertEquals("\"'+value\"", csvValue.invoke(null, "+value"));
        assertEquals("\"'-value\"", csvValue.invoke(null, "-value"));
        assertEquals("\"'@value\"", csvValue.invoke(null, "@value"));
        assertEquals("\"'\tvalue\"", csvValue.invoke(null, "\tvalue"));
        assertEquals("\"'\rvalue\"", csvValue.invoke(null, "\rvalue"));
    }

    private static AnalyticsService service(
            List<SurveyEntity> surveys,
            List<LocalityEntity> localities,
            List<HealthcareResourceEntity> resources,
            ChgsConfigEntity config
    ) {
        SurveyRepository surveyRepository = mock(SurveyRepository.class);
        LocalityRepository localityRepository = mock(LocalityRepository.class);
        HealthcareResourceRepository resourceRepository =
                mock(HealthcareResourceRepository.class);
        ChgsConfigRepository configRepository = mock(ChgsConfigRepository.class);
        when(surveyRepository.findAll()).thenReturn(surveys);
        when(localityRepository.findAll()).thenReturn(localities);
        when(resourceRepository.findAll()).thenReturn(resources);
        when(configRepository.findAll()).thenReturn(List.of(config));
        return new AnalyticsService(
                surveyRepository,
                localityRepository,
                resourceRepository,
                configRepository
        );
    }

    private static ChgsConfigEntity config(int threshold) {
        ChgsConfigEntity config = new ChgsConfigEntity();
        config.setNeedsWeight(25);
        config.setAccessibilityWeight(20);
        config.setAffordabilityWeight(20);
        config.setTransportationWeight(15);
        config.setResourceAvailabilityWeight(15);
        config.setAwarenessWeight(5);
        config.setMinResponseThreshold(threshold);
        return config;
    }

    private static LocalityEntity locality(String name) {
        LocalityEntity locality = new LocalityEntity();
        locality.setName(name);
        locality.setActive(true);
        return locality;
    }

    private static SurveyEntity survey(
            String locality,
            String severity,
            String accessibility,
            String affordability,
            String transportation,
            String awareness
    ) {
        SurveyEntity survey = new SurveyEntity();
        survey.setLocality(locality);
        survey.setSeverity(severity);
        survey.setProblem("Limited care");
        survey.setSupportNeeded("Affordable Pharmacy");
        survey.setReviewStatus("APPROVED");
        survey.setAccessibilityRating(accessibility);
        survey.setAffordabilityRating(affordability);
        survey.setTransportationRating(transportation);
        survey.setAwarenessRating(awareness);
        return survey;
    }

    private static HealthcareResourceEntity resource(
            String name,
            String category,
            String locality,
            boolean verified,
            boolean active
    ) {
        HealthcareResourceEntity resource = new HealthcareResourceEntity();
        resource.setName(name);
        resource.setCategory(category);
        resource.setLocality(locality);
        resource.setVerified(verified);
        resource.setActive(active);
        return resource;
    }
}
