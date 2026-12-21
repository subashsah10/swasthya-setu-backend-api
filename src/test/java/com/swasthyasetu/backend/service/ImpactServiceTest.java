package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.CampImpactStatus;
import com.swasthyasetu.backend.CampOutcomeEntity;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.NeedSnapshotEntity;
import com.swasthyasetu.backend.repository.CampOutcomeRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ImpactServiceTest {

    private HealthCampRepository healthCampRepository;
    private CampOutcomeRepository campOutcomeRepository;
    private NeedSnapshotRepository needSnapshotRepository;
    private ImpactService impactService;

    @BeforeEach
    void setUp() {
        healthCampRepository = mock(HealthCampRepository.class);
        campOutcomeRepository = mock(CampOutcomeRepository.class);
        needSnapshotRepository = mock(NeedSnapshotRepository.class);
        impactService = new ImpactService(
                healthCampRepository,
                campOutcomeRepository,
                needSnapshotRepository,
                new NeedScoringProperties()
        );
    }

    @Test
    void measuresSmoothedRateDeltaAndOutcomeWithoutExposingPrivateFields() {
        LocalDate campDate = utcToday().minusDays(60);
        HealthCampEntity camp = camp(42L, campDate, false, CampStatus.COMPLETED);
        NeedSnapshotEntity before = snapshot(campDate, 0.70, 5, false);
        NeedSnapshotEntity after = snapshot(campDate.plusDays(28), 0.45, 5, false);
        CampOutcomeEntity outcome = new CampOutcomeEntity();
        outcome.setCampId(42L);
        outcome.setAttendees(30);
        outcome.setReferrals(4);
        outcome.setReportedBy("private@example.org");
        outcome.setNotes("private notes");
        outcome.setServicesDelivered("private service description");

        when(healthCampRepository.findById(42L)).thenReturn(Optional.of(camp));
        when(campOutcomeRepository.findByCampId(42L)).thenReturn(Optional.of(outcome));
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        "Sample", false, campDate))
                .thenReturn(Optional.of(before));
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                        "Sample", false, campDate.plusDays(28)))
                .thenReturn(Optional.of(after));

        var response = impactService.impactFor(42L);

        assertEquals(CampImpactStatus.MEASURED, response.impactStatus());
        assertEquals(campDate, response.beforeSnapshotDate());
        assertEquals(0.70, response.beforeRate());
        assertEquals(campDate.plusDays(28), response.afterSnapshotDate());
        assertEquals(0.45, response.afterRate());
        assertEquals(-0.25, response.delta(), 0.000001);
        assertEquals(30, response.attendees());
        assertEquals(4, response.referrals());
        assertEquals(ImpactService.CAUTION, response.caution());
    }

    @Test
    void reportsPendingFollowUpWithAnyAvailableBaselineAndNoAfterValues() {
        LocalDate campDate = utcToday().minusDays(10);
        HealthCampEntity camp = camp(43L, campDate, false, CampStatus.COMPLETED);
        when(healthCampRepository.findById(43L)).thenReturn(Optional.of(camp));
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        "Sample", false, campDate))
                .thenReturn(Optional.of(snapshot(campDate.minusDays(1), 0.55, 5, false)));

        var response = impactService.impactFor(43L);

        assertEquals(CampImpactStatus.PENDING_FOLLOW_UP, response.impactStatus());
        assertEquals(campDate.minusDays(1), response.beforeSnapshotDate());
        assertEquals(0.55, response.beforeRate());
        assertNull(response.afterSnapshotDate());
        assertNull(response.afterRate());
        assertNull(response.delta());
        assertEquals(ImpactService.CAUTION, response.caution());
        verify(needSnapshotRepository, never())
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                        anyString(), anyBoolean(), any(LocalDate.class));
    }

    @Test
    void returnsInsufficientWhenBaselineOrFollowUpIsMissingOrInvalid() {
        LocalDate campDate = utcToday().minusDays(60);
        HealthCampEntity camp = camp(44L, campDate, false, CampStatus.COMPLETED);
        when(healthCampRepository.findById(44L)).thenReturn(Optional.of(camp));
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        "Sample", false, campDate))
                .thenReturn(Optional.empty());
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                        "Sample", false, campDate.plusDays(28)))
                .thenReturn(Optional.of(snapshot(campDate.plusDays(29), 0.4, 5, false)));

        var withoutBaseline = impactService.impactFor(44L);
        assertEquals(CampImpactStatus.INSUFFICIENT_SNAPSHOTS, withoutBaseline.impactStatus());
        assertNull(withoutBaseline.delta());
        assertNull(withoutBaseline.beforeRate());

        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        "Sample", false, campDate))
                .thenReturn(Optional.of(snapshot(campDate, 0.6, 5, false)));
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                        "Sample", false, campDate.plusDays(28)))
                .thenReturn(Optional.empty());

        var withoutFollowUp = impactService.impactFor(44L);
        assertEquals(CampImpactStatus.INSUFFICIENT_SNAPSHOTS, withoutFollowUp.impactStatus());
        assertNull(withoutFollowUp.delta());
        assertNull(withoutFollowUp.afterRate());

        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                        "Sample", false, campDate.plusDays(28)))
                        .thenReturn(Optional.of(snapshot(campDate.plusDays(28), 0.4, 0, false)));
        var invalidFollowUp = impactService.impactFor(44L);
        assertEquals(CampImpactStatus.INSUFFICIENT_SNAPSHOTS, invalidFollowUp.impactStatus());
        assertNull(invalidFollowUp.afterRate());
        assertNull(invalidFollowUp.delta());
    }

    @Test
    void demoCampNeverUsesRealSnapshots() {
        LocalDate campDate = utcToday().minusDays(60);
        HealthCampEntity camp = camp(45L, campDate, true, CampStatus.COMPLETED);
        when(healthCampRepository.findById(45L)).thenReturn(Optional.of(camp));
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        "Sample", true, campDate))
                .thenReturn(Optional.empty());
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                        "Sample", true, campDate.plusDays(28)))
                .thenReturn(Optional.empty());

        var response = impactService.impactFor(45L);

        assertEquals(CampImpactStatus.INSUFFICIENT_SNAPSHOTS, response.impactStatus());
        verify(needSnapshotRepository)
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        "Sample", true, campDate);
        verify(needSnapshotRepository, never())
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        "Sample", false, campDate);
    }

    @Test
    void missingCampThrowsNotFoundException() {
        when(healthCampRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ImpactService.CampNotFoundException.class,
                () -> impactService.impactFor(999L));
    }

    @Test
    void publicFeedFiltersCompletedNonDemoCampsAndCapsAtTwenty() {
        List<HealthCampEntity> returnedByRepository = new ArrayList<>();
        returnedByRepository.add(camp(100L, utcToday(), true, CampStatus.COMPLETED));
        returnedByRepository.add(camp(101L, utcToday(), false, CampStatus.PLANNED));
        returnedByRepository.addAll(IntStream.range(0, 25)
                .mapToObj(index -> camp(
                        (long) index,
                        utcToday().minusDays(60 + index),
                        false,
                        CampStatus.COMPLETED
                ))
                .toList());
        when(healthCampRepository
                .findTop20ByStatusAndDemoDataFalseOrderByCampDateDescIdDesc(CampStatus.COMPLETED))
                .thenReturn(returnedByRepository);
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                        anyString(), eq(false), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(needSnapshotRepository
                .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                        anyString(), eq(false), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(campOutcomeRepository.findByCampId(any())).thenReturn(Optional.empty());

        var feed = impactService.publicImpactFeed(false);

        assertEquals(20, feed.size());
        assertEquals(0L, feed.get(0).campId());
        assertEquals(CampImpactStatus.INSUFFICIENT_SNAPSHOTS, feed.get(0).impactStatus());
        assertTrue(feed.stream().noneMatch(item ->
                item.campId().equals(100L) || item.campId().equals(101L)));
        verify(healthCampRepository)
                .findTop20ByStatusAndDemoDataFalseOrderByCampDateDescIdDesc(CampStatus.COMPLETED);
    }

    private static HealthCampEntity camp(
            Long id,
            LocalDate date,
            boolean demoData,
            CampStatus status
    ) {
        HealthCampEntity camp = new HealthCampEntity();
        camp.setId(id);
        camp.setTitle("Public camp");
        camp.setLocality("Sample");
        camp.setCampType(CampType.GENERAL_MOBILE);
        camp.setCampDate(date);
        camp.setStatus(status);
        camp.setDemoData(demoData);
        return camp;
    }

    private static NeedSnapshotEntity snapshot(
            LocalDate date,
            Double smoothedRate,
            int responseCount,
            boolean demoData
    ) {
        NeedSnapshotEntity snapshot = new NeedSnapshotEntity();
        snapshot.setLocality("Sample");
        snapshot.setSnapshotDate(date);
        snapshot.setSmoothedRate(smoothedRate);
        snapshot.setRawRate(smoothedRate);
        snapshot.setResponseCount(responseCount);
        snapshot.setEffectiveN((double) responseCount);
        snapshot.setDemoData(demoData);
        return snapshot;
    }

    private static LocalDate utcToday() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
