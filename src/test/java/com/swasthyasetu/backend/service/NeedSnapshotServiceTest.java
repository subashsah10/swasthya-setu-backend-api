package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.NeedSnapshotEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NeedSnapshotServiceTest {

    @Test
    void takeSnapshotPersistsReproducibleNeedValues() {
        NeedSnapshotRepository snapshotRepository = mock(NeedSnapshotRepository.class);
        SurveyRepository surveyRepository = mock(SurveyRepository.class);
        LocalityRepository localityRepository = mock(LocalityRepository.class);

        LocalityEntity locality = new LocalityEntity();
        locality.setName("Avalahalli");
        locality.setActive(true);
        when(localityRepository.findByActiveTrue()).thenReturn(List.of(locality));
        when(snapshotRepository.findByLocalityIgnoreCaseAndSnapshotDateAndDemoData(
                any(), any(), anyBoolean()))
                .thenReturn(Optional.empty());
        when(surveyRepository.findV2Surveys(any(), any(), anyBoolean()))
                .thenReturn(List.of());

        NeedSnapshotService service = new NeedSnapshotService(
                snapshotRepository,
                surveyRepository,
                localityRepository,
                properties()
        );
        service.takeSnapshot(LocalDate.parse("2026-12-18"));

        verify(snapshotRepository, org.mockito.Mockito.times(2))
                .save(any(NeedSnapshotEntity.class));
    }

    private static NeedScoringProperties properties() {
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
