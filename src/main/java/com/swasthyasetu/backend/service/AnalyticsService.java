package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.ChgsConfigEntity;
import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.ChgsConfigRepository;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {

    private static final String NO_MATCHING_RESOURCE =
            "No verified matching resource currently available — flagged for admin review";

    private final SurveyRepository surveyRepository;
    private final LocalityRepository localityRepository;
    private final HealthcareResourceRepository resourceRepository;
    private final ChgsConfigRepository configRepository;

    public AnalyticsService(
            SurveyRepository surveyRepository,
            LocalityRepository localityRepository,
            HealthcareResourceRepository resourceRepository,
            ChgsConfigRepository configRepository
    ) {
        this.surveyRepository = surveyRepository;
        this.localityRepository = localityRepository;
        this.resourceRepository = resourceRepository;
        this.configRepository = configRepository;
    }

    public List<LocalityAnalytics> getLocalities(
            boolean includeDemo,
            String locality,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        return createSnapshot(includeDemo, locality, fromDate, toDate).localities();
    }

    public Map<String, Object> getSummary(
            boolean includeDemo,
            String locality,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Snapshot snapshot = createSnapshot(includeDemo, locality, fromDate, toDate);
        List<SurveyEntity> surveys = snapshot.surveys();
        Map<String, Long> concernDistribution = distribution(
                surveys.stream().map(SurveyEntity::getProblem).toList()
        );
        Map<String, Long> supportDistribution = distribution(
                surveys.stream().map(SurveyEntity::getSupportNeeded).toList()
        );

        Map<String, Double> factorAverages = new LinkedHashMap<>();
        factorAverages.put("needs", averageRating(surveys, SurveyEntity::getSeverity));
        factorAverages.put(
                "accessibility",
                averageRating(surveys, SurveyEntity::getAccessibilityRating)
        );
        factorAverages.put(
                "affordability",
                averageRating(surveys, SurveyEntity::getAffordabilityRating)
        );
        factorAverages.put(
                "transportation",
                averageRating(surveys, SurveyEntity::getTransportationRating)
        );
        factorAverages.put(
                "awareness",
                averageRating(surveys, SurveyEntity::getAwarenessRating)
        );
        factorAverages.put(
                "resourceShortage",
                snapshot.localities().isEmpty()
                        ? 0.0
                        : snapshot.localities().stream()
                                .mapToInt(row -> (Integer) row.factorScores()
                                        .get("resourceShortage"))
                                .average()
                                .orElse(0)
        );

        ChgsConfigEntity config = snapshot.config();
        Map<String, Object> weights = weightsMap(config);
        String topConcern = firstDistributionValue(concernDistribution);
        String topSupport = firstDistributionValue(supportDistribution);
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("reports", surveys.size());
        totals.put(
                "approvedReports",
                surveys.stream().filter(s -> !"FLAGGED".equals(s.getReviewStatus())
                        && !"DUPLICATE".equals(s.getReviewStatus())).count()
        );
        totals.put(
                "resolvedReports",
                surveys.stream().filter(s -> "RESOLVED".equals(s.getStatus())).count()
        );

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totals", totals);
        summary.put("localityCount", snapshot.localities().size());
        summary.put("topConcern", topConcern);
        summary.put("topSupport", topSupport);
        summary.put("verifiedResourceCount", snapshot.resources().size());
        summary.put("factorAverages", factorAverages);
        summary.put("concernDistribution", concernDistribution);
        summary.put("supportDistribution", supportDistribution);
        summary.put(
                "chgsFormula",
                "Weighted average of needs, accessibility, affordability, "
                        + "transportation, resource shortage, and awareness scores"
        );
        summary.put("activeWeights", weights);
        summary.put("minResponseThreshold", config.getMinResponseThreshold());
        summary.put("demoDataIncluded", includeDemo);
        return summary;
    }

    public List<LocalityAnalytics> compare(
            List<String> requestedLocalities,
            boolean includeDemo,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Set<String> names = requestedLocalities.stream()
                .map(AnalyticsService::normalize)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return createSnapshot(includeDemo, null, fromDate, toDate)
                .localities()
                .stream()
                .filter(row -> names.contains(normalize(row.name())))
                .toList();
    }

    public String exportCsv(
            boolean includeDemo,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        List<LocalityAnalytics> localities =
                getLocalities(includeDemo, null, fromDate, toDate);
        StringBuilder csv = new StringBuilder(
                "locality,chgsScore,gapBand,responseCount,lowConfidence,"
                        + "needs,accessibility,affordability,transportation,"
                        + "resourceShortage,awareness,topConcern,topSupport,"
                        + "detectedGaps,demoData\n"
        );
        for (LocalityAnalytics row : localities) {
            csv.append(csvValue(row.name())).append(',')
                    .append(row.chgsScore()).append(',')
                    .append(csvValue(row.gapBand())).append(',')
                    .append(row.responseCount()).append(',')
                    .append(row.lowConfidence()).append(',')
                    .append(row.factorScores().get("needs")).append(',')
                    .append(row.factorScores().get("accessibility")).append(',')
                    .append(row.factorScores().get("affordability")).append(',')
                    .append(row.factorScores().get("transportation")).append(',')
                    .append(row.factorScores().get("resourceShortage")).append(',')
                    .append(row.factorScores().get("awareness")).append(',')
                    .append(csvValue(row.topConcern())).append(',')
                    .append(csvValue(row.topSupport())).append(',')
                    .append(csvValue(String.join("; ", row.detectedGaps()))).append(',')
                    .append(row.demoData())
                    .append('\n');
        }
        return csv.toString();
    }

    public static boolean hasValidWeights(ChgsConfigEntity config) {
        if (config == null
                || config.getNeedsWeight() == null
                || config.getAccessibilityWeight() == null
                || config.getAffordabilityWeight() == null
                || config.getTransportationWeight() == null
                || config.getResourceAvailabilityWeight() == null
                || config.getAwarenessWeight() == null
                || config.getMinResponseThreshold() == null
                || config.getMinResponseThreshold() < 1) {
            return false;
        }
        return config.getNeedsWeight()
                + config.getAccessibilityWeight()
                + config.getAffordabilityWeight()
                + config.getTransportationWeight()
                + config.getResourceAvailabilityWeight()
                + config.getAwarenessWeight() == 100;
    }

    public static int ratingScore(String rating, String severityFallback) {
        String value = rating == null || rating.isBlank()
                ? (severityFallback == null ? "" : severityFallback.toUpperCase(Locale.ROOT))
                : rating.toUpperCase(Locale.ROOT);
        return switch (value) {
            case "LOW" -> 25;
            case "MODERATE", "MEDIUM" -> 60;
            case "HIGH" -> 100;
            default -> 0;
        };
    }

    public static int resourceShortageScore(long verifiedResourceCount) {
        if (verifiedResourceCount == 0) return 100;
        if (verifiedResourceCount == 1) return 70;
        if (verifiedResourceCount == 2) return 40;
        return 15;
    }

    private Snapshot createSnapshot(
            boolean includeDemo,
            String localityFilter,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        List<SurveyEntity> surveys = surveyRepository.findAll().stream()
                .filter(survey -> isApproved(survey.getReviewStatus()))
                .filter(survey -> includeDemo || !Boolean.TRUE.equals(survey.getDemoData()))
                .filter(survey -> matchesDate(survey, fromDate, toDate))
                .filter(survey -> localityFilter == null || localityFilter.isBlank()
                        || normalize(survey.getLocality()).equals(normalize(localityFilter)))
                .toList();

        List<HealthcareResourceEntity> resources = resourceRepository.findAll().stream()
                .filter(HealthcareResourceEntity::isActive)
                .filter(HealthcareResourceEntity::isVerified)
                .filter(resource -> includeDemo || !resource.isDemoData())
                .filter(resource -> localityFilter == null || localityFilter.isBlank()
                        || normalize(resource.getLocality()).equals(normalize(localityFilter)))
                .toList();

        List<LocalityEntity> localityEntities = localityRepository.findAll().stream()
                .filter(LocalityEntity::isActive)
                .filter(locality -> includeDemo || !locality.isDemoData())
                .filter(locality -> localityFilter == null || localityFilter.isBlank()
                        || normalize(locality.getName()).equals(normalize(localityFilter)))
                .toList();

        Map<String, LocalityEntity> localityMetadata = new LinkedHashMap<>();
        localityEntities.forEach(
                locality -> localityMetadata.put(normalize(locality.getName()), locality)
        );
        Map<String, List<SurveyEntity>> byLocality = new TreeMap<>();
        for (SurveyEntity survey : surveys) {
            String key = normalize(survey.getLocality());
            if (key.isEmpty()) continue;
            byLocality.computeIfAbsent(key, ignored -> new ArrayList<>()).add(survey);
        }
        for (LocalityEntity locality : localityEntities) {
            byLocality.computeIfAbsent(
                    normalize(locality.getName()),
                    ignored -> new ArrayList<>()
            );
        }

        ChgsConfigEntity config = configRepository.findAll().stream()
                .findFirst()
                .orElseGet(ChgsConfigEntity::new);
        List<LocalityAnalytics> result = byLocality.entrySet().stream()
                .map(entry -> buildLocality(
                        entry.getKey(),
                        entry.getValue(),
                        localityMetadata.get(entry.getKey()),
                        resources,
                        config
                ))
                .sorted(Comparator.comparingInt(LocalityAnalytics::chgsScore)
                        .reversed()
                        .thenComparing(LocalityAnalytics::name))
                .toList();

        return new Snapshot(surveys, resources, result, config);
    }

    private LocalityAnalytics buildLocality(
            String key,
            List<SurveyEntity> surveys,
            LocalityEntity metadata,
            List<HealthcareResourceEntity> resources,
            ChgsConfigEntity config
    ) {
        long verifiedResourceCount = resources.stream()
                .filter(resource -> normalize(resource.getLocality()).equals(key))
                .count();

        int needs = average(surveys, SurveyEntity::getSeverity);
        int accessibility = average(
                surveys,
                SurveyEntity::getAccessibilityRating,
                SurveyEntity::getSeverity
        );
        int affordability = average(
                surveys,
                SurveyEntity::getAffordabilityRating,
                SurveyEntity::getSeverity
        );
        int transportation = average(
                surveys,
                SurveyEntity::getTransportationRating,
                SurveyEntity::getSeverity
        );
        int awareness = average(
                surveys,
                SurveyEntity::getAwarenessRating,
                SurveyEntity::getSeverity
        );
        int resourceShortage = resourceShortageScore(verifiedResourceCount);

        ChgsConfigEntity weights = withDefaults(config);
        int weightedTotal = needs * weights.getNeedsWeight()
                + accessibility * weights.getAccessibilityWeight()
                + affordability * weights.getAffordabilityWeight()
                + transportation * weights.getTransportationWeight()
                + resourceShortage * weights.getResourceAvailabilityWeight()
                + awareness * weights.getAwarenessWeight();
        int totalWeight = weights.getNeedsWeight()
                + weights.getAccessibilityWeight()
                + weights.getAffordabilityWeight()
                + weights.getTransportationWeight()
                + weights.getResourceAvailabilityWeight()
                + weights.getAwarenessWeight();
        int score = totalWeight == 0 ? 0 : Math.round((float) weightedTotal / totalWeight);

        Map<String, Integer> factorScores = new LinkedHashMap<>();
        factorScores.put("needs", needs);
        factorScores.put("accessibility", accessibility);
        factorScores.put("affordability", affordability);
        factorScores.put("transportation", transportation);
        factorScores.put("resourceShortage", resourceShortage);
        factorScores.put("awareness", awareness);

        List<String> gaps = new ArrayList<>();
        if (transportation >= 70 && !surveys.isEmpty()) gaps.add("Transport Desert");
        if (affordability >= 70 && !surveys.isEmpty()) gaps.add("Affordability Barrier");
        if (verifiedResourceCount == 0) gaps.add("Facility Shortage");
        if (awareness >= 70 && !surveys.isEmpty()) gaps.add("Awareness Gap");
        if (accessibility >= 70 && !surveys.isEmpty()) gaps.add("Accessibility Barrier");

        String topConcern = topValue(surveys.stream()
                .map(SurveyEntity::getProblem).toList());
        String topSupport = topValue(surveys.stream()
                .map(SurveyEntity::getSupportNeeded).toList());
        List<Map<String, Object>> recommendations =
                matchResources(metadata == null ? surveys.get(0).getLocality()
                        : metadata.getName(), topSupport, gaps, resources);

        return new LocalityAnalytics(
                metadata == null ? surveys.get(0).getLocality() : metadata.getName(),
                metadata == null ? null : metadata.getLatitude(),
                metadata == null ? null : metadata.getLongitude(),
                score,
                gapBand(score),
                surveys.size(),
                surveys.size() < weights.getMinResponseThreshold(),
                factorScores,
                gaps,
                topConcern,
                topSupport,
                recommendations,
                metadata != null && metadata.isDemoData()
        );
    }

    private List<Map<String, Object>> matchResources(
            String locality,
            String topSupport,
            List<String> detectedGaps,
            List<HealthcareResourceEntity> resources
    ) {
        Set<String> categories = new LinkedHashSet<>();
        categories.addAll(categoriesForSupport(topSupport));
        for (String gap : detectedGaps) {
            switch (gap) {
                case "Transport Desert" -> categories.addAll(
                        List.of("HEALTH_CAMP", "NGO_ORGANIZATION")
                );
                case "Affordability Barrier" -> categories.addAll(
                        List.of("PHARMACY", "NGO_ORGANIZATION")
                );
                case "Facility Shortage" -> categories.addAll(
                        List.of("GOVERNMENT_HOSPITAL", "PHC", "CHC", "CLINIC")
                );
                case "Awareness Gap" -> categories.addAll(
                        List.of("PHC", "HEALTH_CAMP", "NGO_ORGANIZATION")
                );
                case "Accessibility Barrier" -> categories.addAll(
                        List.of("ELDERLY_DISABILITY", "CHC", "NGO_ORGANIZATION")
                );
                default -> { }
            }
        }

        List<Map<String, Object>> matches = resources.stream()
                .filter(resource -> normalize(resource.getLocality()).equals(
                        normalize(locality)
                ))
                .filter(resource -> resource.getCategory() != null
                        && categories.contains(
                                resource.getCategory().toUpperCase(Locale.ROOT)
                        ))
                .map(resource -> {
                    Map<String, Object> match = new LinkedHashMap<>();
                    match.put("name", resource.getName());
                    match.put("category", resource.getCategory());
                    match.put("locality", resource.getLocality());
                    match.put("address", resource.getAddress());
                    match.put("latitude", resource.getLatitude());
                    match.put("longitude", resource.getLongitude());
                    match.put("contactInfo", resource.getContactInfo());
                    match.put("website", resource.getWebsite());
                    match.put("operatingHours", resource.getOperatingHours());
                    match.put("recommendation", "Verified active resource");
                    return match;
                })
                .toList();
        if (!matches.isEmpty()) return matches;

        return List.of(Map.of("recommendation", NO_MATCHING_RESOURCE));
    }

    private List<String> categoriesForSupport(String support) {
        if (support == null) return List.of();
        String value = support.toLowerCase(Locale.ROOT);
        if (value.contains("pharmacy") || value.contains("affordable")) {
            return List.of("PHARMACY");
        }
        if (value.contains("women")) return List.of("WOMENS_HEALTH");
        if (value.contains("elderly") || value.contains("disability")) {
            return List.of("ELDERLY_DISABILITY");
        }
        if (value.contains("nutrition")) return List.of("NUTRITION_SUPPORT");
        if (value.contains("camp") || value.contains("mobile")) {
            return List.of("HEALTH_CAMP");
        }
        if (value.contains("hospital") || value.contains("clinic")) {
            return List.of("GOVERNMENT_HOSPITAL", "PHC", "CHC", "CLINIC");
        }
        return List.of("NGO_ORGANIZATION");
    }

    private static boolean isApproved(String reviewStatus) {
        return reviewStatus == null || reviewStatus.isBlank()
                || "APPROVED".equalsIgnoreCase(reviewStatus);
    }

    private static boolean matchesDate(
            SurveyEntity survey,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        if (fromDate == null && toDate == null) return true;
        LocalDate date = survey.getCreatedAt() == null
                ? parseLegacyDate(survey.getTimestamp())
                : survey.getCreatedAt().atZone(java.time.ZoneOffset.UTC).toLocalDate();
        if (date == null) return false;
        return (fromDate == null || !date.isBefore(fromDate))
                && (toDate == null || !date.isAfter(toDate));
    }

    private static LocalDate parseLegacyDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Instant.parse(value).atZone(java.time.ZoneOffset.UTC).toLocalDate();
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value).toLocalDate();
            } catch (DateTimeParseException ignoredAgain) {
                try {
                    return LocalDate.parse(value);
                } catch (DateTimeParseException ignoredFinal) {
                    return null;
                }
            }
        }
    }

    private static ChgsConfigEntity withDefaults(ChgsConfigEntity config) {
        if (config.getNeedsWeight() == null) config.setNeedsWeight(25);
        if (config.getAccessibilityWeight() == null) config.setAccessibilityWeight(20);
        if (config.getAffordabilityWeight() == null) config.setAffordabilityWeight(20);
        if (config.getTransportationWeight() == null) config.setTransportationWeight(15);
        if (config.getResourceAvailabilityWeight() == null) {
            config.setResourceAvailabilityWeight(15);
        }
        if (config.getAwarenessWeight() == null) config.setAwarenessWeight(5);
        if (config.getMinResponseThreshold() == null) config.setMinResponseThreshold(3);
        return config;
    }

    private static Map<String, Object> weightsMap(ChgsConfigEntity source) {
        ChgsConfigEntity config = withDefaults(source);
        Map<String, Object> weights = new LinkedHashMap<>();
        weights.put("needs", config.getNeedsWeight());
        weights.put("accessibility", config.getAccessibilityWeight());
        weights.put("affordability", config.getAffordabilityWeight());
        weights.put("transportation", config.getTransportationWeight());
        weights.put("resourceAvailability", config.getResourceAvailabilityWeight());
        weights.put("awareness", config.getAwarenessWeight());
        return weights;
    }

    private static int average(List<SurveyEntity> surveys, StringGetter getter) {
        return average(surveys, ignored -> null, getter);
    }

    private static int average(
            List<SurveyEntity> surveys,
            StringGetter ratingGetter,
            StringGetter fallbackGetter
    ) {
        if (surveys.isEmpty()) return 0;
        return (int) Math.round(surveys.stream()
                .mapToInt(survey -> ratingScore(
                        ratingGetter.get(survey),
                        fallbackGetter.get(survey)
                ))
                .average()
                .orElse(0));
    }

    private static Map<String, Long> distribution(List<String> values) {
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.groupingBy(
                        value -> value,
                        TreeMap::new,
                        Collectors.counting()
                ))
                .entrySet()
                .stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
    }

    private static String firstDistributionValue(Map<String, Long> distribution) {
        return distribution.keySet().stream().findFirst().orElse(null);
    }

    private static String topValue(List<String> values) {
        return firstDistributionValue(distribution(values));
    }

    private static double averageRating(List<SurveyEntity> surveys, StringGetter getter) {
        if (surveys.isEmpty()) return 0.0;
        return surveys.stream()
                .mapToInt(survey -> ratingScore(null, getter.get(survey)))
                .average()
                .orElse(0);
    }

    private static String gapBand(int score) {
        if (score <= 25) return "Lower reported gap";
        if (score <= 50) return "Moderate reported gap";
        if (score <= 75) return "High reported gap";
        return "Very high reported gap";
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String csvValue(String value) {
        if (value == null) return "";
        String safeValue = value;
        char first = safeValue.isEmpty() ? '\0' : safeValue.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@'
                || first == '\t' || first == '\r') {
            safeValue = "'" + safeValue;
        }
        return "\"" + safeValue.replace("\"", "\"\"") + "\"";
    }

    @FunctionalInterface
    private interface StringGetter {
        String get(SurveyEntity survey);
    }

    private record Snapshot(
            List<SurveyEntity> surveys,
            List<HealthcareResourceEntity> resources,
            List<LocalityAnalytics> localities,
            ChgsConfigEntity config
    ) {}

    public record LocalityAnalytics(
            String name,
            Double latitude,
            Double longitude,
            int chgsScore,
            String gapBand,
            int responseCount,
            boolean lowConfidence,
            Map<String, Integer> factorScores,
            List<String> detectedGaps,
            String topConcern,
            String topSupport,
            List<Map<String, Object>> matchedResources,
            boolean demoData
    ) {}
}
