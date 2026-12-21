package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.scoring.CommunityContext;
import com.swasthyasetu.backend.scoring.CommunityContextInput;
import com.swasthyasetu.backend.scoring.CommunityContextSummarizer;
import com.swasthyasetu.backend.scoring.LocalityNeed;
import com.swasthyasetu.backend.scoring.NeedScoringEngine;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import com.swasthyasetu.backend.scoring.ScoringInput;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Service
public class NeedAnalyticsService {

    private final SurveyRepository surveyRepository;
    private final LocalityRepository localityRepository;
    private final NeedScoringProperties properties;
    private final NeedScoringEngine engine;
    private final CommunityContextSummarizer communityContextSummarizer =
            new CommunityContextSummarizer();

    public NeedAnalyticsService(
            SurveyRepository surveyRepository,
            LocalityRepository localityRepository,
            NeedScoringProperties properties
    ) {
        this.surveyRepository = surveyRepository;
        this.localityRepository = localityRepository;
        this.properties = properties;
        this.engine = new NeedScoringEngine(properties);
    }

    public List<LocalityNeedView> localities(
            boolean includeDemo,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        return calculate(includeDemo, fromDate, toDate).stream()
                .sorted(Comparator
                        .comparing((LocalityNeedView view) ->
                                view.need().status() == LocalityNeed.Status.INSUFFICIENT_DATA)
                        .thenComparing(view ->
                                view.need().smoothedRate() == null
                                        ? 0 : -view.need().smoothedRate()))
                .toList();
    }

    public LocalityNeedView locality(String name, boolean includeDemo) {
        String localityName = name == null ? "" : name.trim();
        return calculate(includeDemo, null, null).stream()
                .filter(view -> view.name().equalsIgnoreCase(localityName))
                .findFirst()
                .orElseGet(() -> new LocalityNeedView(
                        localityName, null, null,
                        new LocalityNeed(
                                LocalityNeed.Status.INSUFFICIENT_DATA, 0,
                                null, null, null, null, null, null, null, null, null
                        ),
                        communityContextSummarizer.summarize(
                                List.of(), properties.getMinResponses()),
                        null
                ));
    }

    public Map<String, Object> summary(boolean includeDemo) {
        List<LocalityNeedView> views = calculate(includeDemo, null, null);
        List<SurveyEntity> surveys = load(includeDemo, null, null);
        boolean enoughData = surveys.size() >= properties.getMinResponses();
        Double cityWide = enoughData ? pooledPrior(surveys, Instant.now()) : null;
        Map<Barrier, Double> top = new LinkedHashMap<>();
        for (Barrier barrier : Barrier.values()) {
            top.put(barrier, 0.0);
        }
        double denominator = 0;
        for (SurveyEntity survey : surveys) {
            double weight = recencyWeight(survey);
            if (unmetWeight(survey.getCareOutcome()) > 0) {
                denominator += weight * unmetWeight(survey.getCareOutcome());
            }
            for (Barrier barrier : survey.getBarriers()) {
                top.merge(barrier,
                        weight * unmetWeight(survey.getCareOutcome()), Double::sum);
            }
        }
        Barrier topBarrier = enoughData ? top.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey).orElse(null) : null;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", Instant.now().toString());
        result.put("localityCount", views.size());
        result.put("responseCount", surveys.size());
        result.put("cityWideRate", cityWide);
        result.put("topBarrier", topBarrier);
        result.put("cityWideStatus", enoughData ? "OK" : "INSUFFICIENT_DATA");
        result.put("insufficientDataLocalities",
                views.stream().filter(view ->
                        view.need().status() == LocalityNeed.Status.INSUFFICIENT_DATA).count());
        return result;
    }

    private List<LocalityNeedView> calculate(
            boolean includeDemo,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Instant now = Instant.now();
        Instant from = fromDate == null ? null : fromDate.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = toDate == null ? null : toDate.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        List<SurveyEntity> surveys = surveyRepository.findV2Surveys(from, to, includeDemo);
        List<SurveyEntity> contextSurveys =
                surveyRepository.findApprovedV2ForContext(from, to, includeDemo);
        double prior = pooledPrior(surveys, now);
        if (surveys.isEmpty()) prior = properties.getFallbackPrior();

        List<LocalityEntity> active = localityRepository.findByActiveTrue();
        Map<String, List<SurveyEntity>> grouped = new LinkedHashMap<>();
        for (LocalityEntity locality : active) {
            grouped.put(localityKey(locality.getName()), new ArrayList<>());
        }
        for (SurveyEntity survey : surveys) {
            if (survey.getLocality() != null) {
                grouped.computeIfAbsent(
                        localityKey(survey.getLocality()),
                        ignored -> new ArrayList<>()
                ).add(survey);
            }
        }
        Map<String, List<CommunityContextInput>> contextByLocality = new LinkedHashMap<>();
        for (SurveyEntity survey : contextSurveys) {
            if (survey.getLocality() == null) {
                continue;
            }
            String localityKey = localityKey(survey.getLocality());
            contextByLocality.computeIfAbsent(localityKey, ignored -> new ArrayList<>())
                    .add(new CommunityContextInput(
                            survey.getKnowsFreeServices(),
                            survey.getSupportPreference(),
                            survey.getNearbyFacilities(),
                            survey.getTravelTimeBand(),
                            survey.getTravelMinutes()
                    ));
        }

        List<LocalityNeedView> views = new ArrayList<>();
        for (LocalityEntity locality : active) {
            List<SurveyEntity> localSurveys =
                    grouped.getOrDefault(localityKey(locality.getName()), List.of());
            LocalityNeed need = engine.compute(
                    localSurveys.stream().map(this::toInput).toList(),
                    now,
                    prior
            );
            views.add(new LocalityNeedView(
                    locality.getName(),
                    locality.getLatitude(),
                    locality.getLongitude(),
                    need,
                    communityContextSummarizer.summarize(
                            contextByLocality.getOrDefault(
                                    localityKey(locality.getName()), List.of()),
                            properties.getMinResponses()
                    ),
                    locality.getCatchmentRadiusKm()
            ));
        }
        return views;
    }

    private static String localityKey(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    private List<SurveyEntity> load(
            boolean includeDemo,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Instant from = fromDate == null ? null : fromDate.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = toDate == null ? null : toDate.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        return surveyRepository.findV2Surveys(from, to, includeDemo);
    }

    private double pooledPrior(List<SurveyEntity> surveys, Instant now) {
        double s = 0;
        double n = 0;
        for (SurveyEntity survey : surveys) {
            double weight = recencyWeight(survey, now);
            n += weight;
            s += weight * unmetWeight(survey.getCareOutcome());
        }
        return n == 0 ? properties.getFallbackPrior() : s / n;
    }

    private double recencyWeight(SurveyEntity survey) {
        return recencyWeight(survey, Instant.now());
    }

    private double recencyWeight(SurveyEntity survey, Instant now) {
        if (survey.getCreatedAt() == null) return 1;
        double ageDays = Math.max(0,
                Duration.between(survey.getCreatedAt(), now).toMillis() / 86_400_000.0);
        return Math.pow(0.5, ageDays / properties.getHalfLifeDays());
    }

    private ScoringInput toInput(SurveyEntity survey) {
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

    private static double unmetWeight(CareOutcome outcome) {
        if (outcome == CareOutcome.NOT_RECEIVED) return 1.0;
        if (outcome == CareOutcome.DELAYED) return 0.5;
        return 0.0;
    }

    public record LocalityNeedView(
            String name,
            Double latitude,
            Double longitude,
            LocalityNeed need,
            CommunityContext context,
            Double catchmentRadiusKm
    ) {
        public LocalityNeedView(
                String name,
                Double latitude,
                Double longitude,
                LocalityNeed need,
                CommunityContext context
        ) {
            this(name, latitude, longitude, need, context, null);
        }

        public LocalityNeedView(
                String name,
                Double latitude,
                Double longitude,
                LocalityNeed need
        ) {
            this(name, latitude, longitude, need, null, null);
        }
    }
}
