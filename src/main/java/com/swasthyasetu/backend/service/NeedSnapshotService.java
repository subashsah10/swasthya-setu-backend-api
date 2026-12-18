package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.NeedSnapshotEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.scoring.LocalityNeed;
import com.swasthyasetu.backend.scoring.NeedScoringEngine;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import com.swasthyasetu.backend.scoring.ScoringInput;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

@Service
public class NeedSnapshotService {

    private final NeedSnapshotRepository snapshotRepository;
    private final SurveyRepository surveyRepository;
    private final LocalityRepository localityRepository;
    private final NeedScoringProperties properties;
    private final NeedScoringEngine engine;

    public NeedSnapshotService(
            NeedSnapshotRepository snapshotRepository,
            SurveyRepository surveyRepository,
            LocalityRepository localityRepository,
            NeedScoringProperties properties
    ) {
        this.snapshotRepository = snapshotRepository;
        this.surveyRepository = surveyRepository;
        this.localityRepository = localityRepository;
        this.properties = properties;
        this.engine = new NeedScoringEngine(properties);
    }

    @Scheduled(cron = "0 0 2 * * *", zone = "UTC")
    public void dailySnapshot() {
        takeSnapshot(LocalDate.now(ZoneOffset.UTC));
    }

    public void takeSnapshot(LocalDate asOf) {
        List<LocalityEntity> localities = localityRepository.findByActiveTrue();
        takeSnapshot(asOf, false, localities);
        takeSnapshot(asOf, true, localities);
    }

    public void takeSnapshot(LocalDate asOf, boolean demoData) {
        takeSnapshot(asOf, demoData, localityRepository.findByActiveTrue());
    }

    private void takeSnapshot(
            LocalDate asOf,
            boolean demoData,
            List<LocalityEntity> localities
    ) {
        Instant endOfAsOf = asOf.atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC);
        List<SurveyEntity> surveys = surveyRepository.findV2Surveys(null, endOfAsOf, demoData);
        double prior = pooledPrior(surveys, endOfAsOf);
        for (LocalityEntity locality : localities) {
            List<SurveyEntity> localSurveys = surveys.stream()
                    .filter(survey -> survey.getLocality() != null
                            && survey.getLocality().equalsIgnoreCase(locality.getName()))
                    .filter(survey -> !Boolean.TRUE.equals(demoData)
                            ? !Boolean.TRUE.equals(survey.getDemoData())
                            : Boolean.TRUE.equals(survey.getDemoData()))
                    .toList();
            LocalityNeed need = engine.compute(
                    localSurveys.stream().map(this::input).toList(),
                    endOfAsOf,
                    prior
            );
            NeedSnapshotEntity snapshot = snapshotRepository
                    .findByLocalityIgnoreCaseAndSnapshotDateAndDemoData(
                            locality.getName(), asOf, demoData)
                    .orElseGet(NeedSnapshotEntity::new);
            snapshot.setLocality(locality.getName());
            snapshot.setSnapshotDate(asOf);
            snapshot.setDemoData(demoData);
            snapshot.setResponseCount(localSurveys.size());
            snapshot.setEffectiveN(need.effectiveN() == null ? 0.0 : need.effectiveN());
            snapshot.setRawRate(need.rawRate());
            snapshot.setSmoothedRate(need.smoothedRate());
            snapshot.setCiLow(need.ciLow());
            snapshot.setCiHigh(need.ciHigh());
            snapshotRepository.save(snapshot);
        }
    }

    public void backfill(int weeks) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (int i = 0; i < weeks; i++) {
            takeSnapshot(today.minusWeeks(i));
        }
    }

    public void ensureLazySnapshot() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant staleBefore = Instant.now().minus(java.time.Duration.ofHours(24));
        List<NeedSnapshotEntity> snapshots = snapshotRepository.findAll();
        List<LocalityEntity> activeLocalities = localityRepository.findByActiveTrue();

        for (boolean demoData : List.of(false, true)) {
            List<LocalityEntity> missingLocalities = activeLocalities.stream()
                    .filter(locality -> needsSnapshot(
                            locality.getName(), demoData, today, staleBefore, snapshots))
                    .toList();
            if (!missingLocalities.isEmpty()) {
                takeSnapshot(today, demoData, missingLocalities);
            }
        }
    }

    private static boolean needsSnapshot(
            String locality,
            boolean demoData,
            LocalDate today,
            Instant staleBefore,
            List<NeedSnapshotEntity> snapshots
    ) {
        List<NeedSnapshotEntity> localitySnapshots = snapshots.stream()
                .filter(snapshot -> snapshot.isDemoData() == demoData)
                .filter(snapshot -> snapshot.getLocality() != null
                        && snapshot.getLocality().equalsIgnoreCase(locality))
                .toList();
        boolean hasSnapshotToday = localitySnapshots.stream()
                .anyMatch(snapshot -> today.equals(snapshot.getSnapshotDate()));
        boolean latestIsStale = localitySnapshots.stream()
                .map(NeedSnapshotEntity::getCreatedAt)
                .filter(createdAt -> createdAt != null)
                .max(Instant::compareTo)
                .map(createdAt -> createdAt.isBefore(staleBefore))
                .orElse(true);
        return !hasSnapshotToday || latestIsStale;
    }

    private double pooledPrior(List<SurveyEntity> surveys, Instant now) {
        double s = 0;
        double n = 0;
        for (SurveyEntity survey : surveys) {
            double ageDays = survey.getCreatedAt() == null ? 0
                    : Math.max(0, java.time.Duration.between(survey.getCreatedAt(), now).toMillis()
                            / 86_400_000.0);
            double weight = Math.pow(0.5, ageDays / properties.getHalfLifeDays());
            n += weight;
            s += weight * unmetWeight(survey);
        }
        return n == 0 ? properties.getFallbackPrior() : s / n;
    }

    private ScoringInput input(SurveyEntity survey) {
        return new ScoringInput(
                survey.getCreatedAt(),
                survey.getCareOutcome(),
                survey.getBarriers(),
                survey.getTravelMinutes() != null
                        ? survey.getTravelMinutes()
                        : survey.getTravelTimeBand() == null
                                ? null
                                : survey.getTravelTimeBand().representativeMinutes()
        );
    }

    private static double unmetWeight(SurveyEntity survey) {
        if (survey.getCareOutcome() == com.swasthyasetu.backend.CareOutcome.NOT_RECEIVED) return 1;
        if (survey.getCareOutcome() == com.swasthyasetu.backend.CareOutcome.DELAYED) return 0.5;
        return 0;
    }
}
