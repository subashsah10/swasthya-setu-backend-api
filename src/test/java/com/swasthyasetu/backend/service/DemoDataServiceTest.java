package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.scoring.LocalityNeed;
import com.swasthyasetu.backend.scoring.NeedScoringEngine;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import com.swasthyasetu.backend.scoring.ScoringInput;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoDataServiceTest {

    @Test
    void resetAddsRepeatableV2DemoSurveysAndKeepsLegacyReturnCount() {
        SurveyRepository surveyRepository = mock(SurveyRepository.class);
        LocalityRepository localityRepository = mock(LocalityRepository.class);
        HealthcareResourceRepository resourceRepository =
                mock(HealthcareResourceRepository.class);
        when(surveyRepository.findAll()).thenReturn(List.of());
        when(resourceRepository.findAll()).thenReturn(List.of());

        List<String> names = List.of(
                "Avalahalli", "Yelahanka", "Harohalli",
                "Whitefield", "Kengeri", "Devanahalli"
        );
        for (String name : names) {
            LocalityEntity locality = new LocalityEntity();
            locality.setName(name);
            locality.setActive(true);
            locality.setDemoData(true);
            locality.setLatitude(13.0);
            locality.setLongitude(77.0);
            when(localityRepository.findByNameIgnoreCase(name))
                    .thenReturn(Optional.of(locality));
        }

        DemoDataService service = new DemoDataService(
                surveyRepository, localityRepository, resourceRepository
        );

        assertEquals(4, service.resetDemoSurveys());
        assertEquals(4, service.resetDemoSurveys());
        ArgumentCaptor<Iterable<SurveyEntity>> captor =
                ArgumentCaptor.forClass(Iterable.class);
        verify(surveyRepository, org.mockito.Mockito.times(2)).saveAll(captor.capture());
        List<SurveyEntity> saved = (List<SurveyEntity>) captor.getAllValues().get(0);
        List<SurveyEntity> repeated = (List<SurveyEntity>) captor.getAllValues().get(1);
        assertEquals(244, saved.size());
        assertEquals(240,
                saved.stream().filter(s -> Integer.valueOf(2).equals(s.getSchemaVersion()))
                        .count());
        assertEquals(v2BarrierSets(saved), v2BarrierSets(repeated));

        NeedScoringEngine engine = new NeedScoringEngine(scoringProperties());
        Instant now = Instant.now();
        for (String name : names) {
            List<SurveyEntity> localitySurveys = saved.stream()
                    .filter(survey -> name.equals(survey.getLocality()))
                    .filter(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion()))
                    .toList();
            var need = engine.compute(
                    localitySurveys.stream()
                            .map(survey -> new ScoringInput(
                                    survey.getCreatedAt(),
                                    survey.getCareOutcome(),
                                    survey.getBarriers(),
                                    survey.getTravelMinutes()
                            ))
                            .toList(),
                    now,
                    0.30
            );
            assertEquals(LocalityNeed.Status.OK, need.status());
            assertTrue(need.barrierShares().values().stream()
                    .anyMatch(share -> share > 0.0), name + " has no unmet barriers");
            assertFalse(need.barrierShares().values().stream()
                    .anyMatch(share -> share == 1.0), name + " has a 100% barrier share");
        }
    }

    private static List<Set<Barrier>> v2BarrierSets(List<SurveyEntity> surveys) {
        return surveys.stream()
                .filter(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion()))
                .map(SurveyEntity::getBarriers)
                .collect(Collectors.toList());
    }

    private static NeedScoringProperties scoringProperties() {
        NeedScoringProperties properties = new NeedScoringProperties();
        properties.setHalfLifeDays(90);
        properties.setPriorStrength(5);
        properties.setFallbackPrior(0.30);
        properties.setMinResponses(5);
        properties.setConfidenceHighN(30);
        properties.setConfidenceMediumN(15);
        return properties;
    }
}
