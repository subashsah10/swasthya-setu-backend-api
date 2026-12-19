package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CampOutcomeEntity;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.KnowsFreeServices;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.NearbyFacility;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.SupportPreference;
import com.swasthyasetu.backend.TravelTimeBand;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.CampOutcomeRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.scoring.LocalityNeed;
import com.swasthyasetu.backend.scoring.NeedScoringEngine;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import com.swasthyasetu.backend.scoring.ScoringInput;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
        HealthCampRepository campRepository = mock(HealthCampRepository.class);
        CampOutcomeRepository campOutcomeRepository = mock(CampOutcomeRepository.class);
        NeedSnapshotRepository snapshotRepository = mock(NeedSnapshotRepository.class);
        NeedSnapshotService snapshotService = mock(NeedSnapshotService.class);
        when(surveyRepository.findAll()).thenReturn(List.of());
        when(resourceRepository.findAll()).thenReturn(List.of());
        when(campRepository.save(any(HealthCampEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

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
                surveyRepository, localityRepository, resourceRepository,
                campRepository, campOutcomeRepository, snapshotRepository, snapshotService
        );

        assertEquals(4, service.resetDemoSurveys());
        assertEquals(4, service.resetDemoSurveys());
        ArgumentCaptor<Iterable<SurveyEntity>> captor =
                ArgumentCaptor.forClass(Iterable.class);
        verify(surveyRepository, org.mockito.Mockito.times(2)).saveAll(captor.capture());
        List<SurveyEntity> saved = (List<SurveyEntity>) captor.getAllValues().get(0);
        List<SurveyEntity> repeated = (List<SurveyEntity>) captor.getAllValues().get(1);
        assertEquals(484, saved.size());
        assertEquals(480,
                saved.stream().filter(s -> Integer.valueOf(2).equals(s.getSchemaVersion()))
                        .count());
        assertEquals(v2BarrierSets(saved), v2BarrierSets(repeated));
        assertEquals(v2ContextFields(saved), v2ContextFields(repeated));
        assertEquals(v2TravelMinutes(saved), v2TravelMinutes(repeated));
        assertTrue(saved.stream()
                .filter(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion()))
                .allMatch(survey -> survey.getTravelTimeBand() != null
                        && survey.getNearbyFacilities() != null
                        && !survey.getNearbyFacilities().isEmpty()
                        && survey.getSupportPreference() != null
                        && survey.getKnowsFreeServices() != null));
        assertTrue(saved.stream()
                .filter(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion()))
                .allMatch(survey -> {
                    Integer representative = survey.getTravelTimeBand()
                            .representativeMinutes();
                    return representative == null
                            ? survey.getTravelMinutes() == null
                            : Math.abs(survey.getTravelMinutes() - representative) <= 5;
                }));
        assertTrue(saved.stream()
                .anyMatch(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion())
                        && Boolean.FALSE.equals(survey.getNeededCare())));
        assertTrue(saved.stream()
                .filter(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion()))
                .filter(survey -> Boolean.FALSE.equals(survey.getNeededCare()))
                .allMatch(survey -> survey.getTravelTimeBand() != null
                        && !survey.getNearbyFacilities().isEmpty()
                        && survey.getSupportPreference() != null
                        && survey.getKnowsFreeServices() != null));
        assertTrue(saved.stream().allMatch(survey -> Boolean.TRUE.equals(survey.getDemoData())));

        ArgumentCaptor<HealthCampEntity> campCaptor =
                ArgumentCaptor.forClass(HealthCampEntity.class);
        verify(campRepository, org.mockito.Mockito.times(10)).save(campCaptor.capture());
        List<HealthCampEntity> createdCamps = campCaptor.getAllValues().subList(0, 5);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        assertEquals(List.of(
                today.minusDays(70), today.minusDays(50), today.minusDays(35),
                today.plusDays(10), today.plusDays(24)),
                createdCamps.stream().map(HealthCampEntity::getCampDate).toList());
        assertEquals(3, createdCamps.stream()
                .filter(camp -> camp.getStatus() == CampStatus.COMPLETED).count());
        assertTrue(createdCamps.stream().allMatch(camp -> camp.isDemoData()
                && camp.getTitle().startsWith("[Demo]") && camp.getCampType() != null));

        ArgumentCaptor<CampOutcomeEntity> outcomeCaptor =
                ArgumentCaptor.forClass(CampOutcomeEntity.class);
        verify(campOutcomeRepository, org.mockito.Mockito.times(6))
                .save(outcomeCaptor.capture());
        assertTrue(outcomeCaptor.getAllValues().stream().allMatch(outcome ->
                outcome.getAttendees() >= 90 && outcome.getAttendees() <= 140
                        && outcome.getReferrals() >= 8 && outcome.getReferrals() <= 20
                        && "Demo: general check-up and medicine counselling"
                                .equals(outcome.getServicesDelivered())));
        verify(snapshotService, org.mockito.Mockito.times(12))
                .takeSnapshot(any(LocalDate.class), org.mockito.ArgumentMatchers.eq(true));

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

    private static List<ContextFields> v2ContextFields(List<SurveyEntity> surveys) {
        return surveys.stream()
                .filter(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion()))
                .map(survey -> new ContextFields(
                        survey.getTravelTimeBand(),
                        survey.getNearbyFacilities(),
                        survey.getSupportPreference(),
                        survey.getKnowsFreeServices()
                ))
                .toList();
    }

    private static List<TravelFields> v2TravelMinutes(List<SurveyEntity> surveys) {
        return surveys.stream()
                .filter(survey -> Integer.valueOf(2).equals(survey.getSchemaVersion()))
                .map(survey -> new TravelFields(
                        survey.getTravelTimeBand(), survey.getTravelMinutes()))
                .toList();
    }

    private record ContextFields(
            TravelTimeBand travelTimeBand,
            Set<NearbyFacility> nearbyFacilities,
            SupportPreference supportPreference,
            KnowsFreeServices knowsFreeServices
    ) {}

    private record TravelFields(TravelTimeBand travelTimeBand, Integer travelMinutes) {}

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
