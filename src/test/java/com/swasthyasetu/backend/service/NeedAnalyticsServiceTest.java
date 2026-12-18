package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.TravelTimeBand;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NeedAnalyticsServiceTest {

    @Test
    void scoringAverageFallsBackToTravelBandAndIgnoresUnknownBands() {
        SurveyRepository surveyRepository = mock(SurveyRepository.class);
        LocalityRepository localityRepository = mock(LocalityRepository.class);
        Instant createdAt = Instant.now();
        List<SurveyEntity> surveys = List.of(
                survey(TravelTimeBand.UNDER_15, null, createdAt),
                survey(TravelTimeBand.FROM_15_TO_30, null, createdAt),
                survey(TravelTimeBand.FROM_31_TO_60, null, createdAt),
                survey(TravelTimeBand.OVER_60, null, createdAt),
                survey(TravelTimeBand.UNKNOWN, null, createdAt),
                survey(TravelTimeBand.UNKNOWN, 50, createdAt)
        );
        when(surveyRepository.findV2Surveys(any(), any(), anyBoolean()))
                .thenReturn(surveys);
        when(surveyRepository.findApprovedV2ForContext(any(), any(), anyBoolean()))
                .thenReturn(surveys);
        LocalityEntity locality = new LocalityEntity();
        locality.setName("Test locality");
        locality.setActive(true);
        when(localityRepository.findByActiveTrue()).thenReturn(List.of(locality));

        NeedAnalyticsService service = new NeedAnalyticsService(
                surveyRepository,
                localityRepository,
                scoringProperties()
        );

        var result = service.localities(false, null, null).get(0);

        assertEquals(40.2, result.need().avgTravelMinutes(), 0.0001);
    }

    private static SurveyEntity survey(
            TravelTimeBand band,
            Integer travelMinutes,
            Instant createdAt
    ) {
        SurveyEntity survey = new SurveyEntity();
        survey.setLocality("Test locality");
        survey.setSchemaVersion(2);
        survey.setNeededCare(true);
        survey.setCareOutcome(CareOutcome.NOT_RECEIVED);
        survey.setBarriers(Set.of(Barrier.COST));
        survey.setReviewStatus("APPROVED");
        survey.setCreatedAt(createdAt);
        survey.setTravelTimeBand(band);
        survey.setTravelMinutes(travelMinutes);
        return survey;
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
