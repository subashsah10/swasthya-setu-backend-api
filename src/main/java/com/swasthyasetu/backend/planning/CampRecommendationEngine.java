package com.swasthyasetu.backend.planning;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.scoring.LocalityNeed;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class CampRecommendationEngine {

    private final double maxFacilityKm;

    public CampRecommendationEngine(double maxFacilityKm) {
        if (!Double.isFinite(maxFacilityKm) || maxFacilityKm <= 0) {
            throw new IllegalArgumentException("maxFacilityKm must be greater than zero");
        }
        this.maxFacilityKm = maxFacilityKm;
    }

    public List<CampRecommendation> recommend(
            List<LocalityPlanningInput> inputs,
            int campsAvailable
    ) {
        if (inputs == null || inputs.isEmpty() || campsAvailable <= 0) {
            return List.of();
        }

        double maxPopulation = inputs.stream()
                .filter(Objects::nonNull)
                .map(LocalityPlanningInput::population)
                .filter(Objects::nonNull)
                .filter(population -> population > 0)
                .mapToDouble(Integer::doubleValue)
                .max()
                .orElse(0.0);

        List<Candidate> candidates = new ArrayList<>();
        for (LocalityPlanningInput input : inputs) {
            if (input == null || input.status() != LocalityNeed.Status.OK) {
                continue;
            }

            double rate = Objects.requireNonNull(
                    input.smoothedRate(), "smoothedRate is required for OK localities");
            LocalityNeed.Confidence confidence = Objects.requireNonNull(
                    input.confidence(), "confidence is required for OK localities");
            double populationWeight = populationWeight(input.population(), maxPopulation);
            double access = accessWeight(input.nearestVerifiedFacilityKm());

            for (CampType campType : CampType.values()) {
                double fit = fit(campType, input.barrierShares());
                if (!(fit > 0.0)) {
                    continue;
                }

                double cooldown = input.recentCampTypes().contains(campType) ? 0.3 : 1.0;
                double priority = rate
                        * fit
                        * populationWeight
                        * access
                        * confidenceFactor(confidence)
                        * cooldown;
                candidates.add(new Candidate(
                        input.name(),
                        campType,
                        priority,
                        reasons(input, campType, cooldown < 1.0)
                ));
            }
        }

        candidates.sort(Comparator.comparingDouble(Candidate::priority)
                .reversed()
                .thenComparing(
                        Candidate::locality,
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(candidate -> candidate.campType().name()));

        List<CampRecommendation> recommendations = new ArrayList<>();
        Set<String> selectedLocalities = new HashSet<>();
        for (Candidate candidate : candidates) {
            if (!selectedLocalities.add(candidate.locality())) {
                continue;
            }
            recommendations.add(new CampRecommendation(
                    candidate.locality(),
                    candidate.campType(),
                    candidate.priority(),
                    candidate.reasons()
            ));
            if (recommendations.size() == campsAvailable) {
                break;
            }
        }
        return List.copyOf(recommendations);
    }

    private double populationWeight(Integer population, double maxPopulation) {
        if (population == null || maxPopulation <= 0.0) {
            return 1.0;
        }
        double relativePopulation = Math.max(0.0, population / maxPopulation);
        return 0.4 + 0.6 * Math.sqrt(Math.min(1.0, relativePopulation));
    }

    private double accessWeight(Double nearestVerifiedFacilityKm) {
        if (nearestVerifiedFacilityKm == null) {
            return 1.0;
        }
        return 1.0 + Math.min(nearestVerifiedFacilityKm, maxFacilityKm) / maxFacilityKm;
    }

    private static double confidenceFactor(LocalityNeed.Confidence confidence) {
        return switch (confidence) {
            case HIGH -> 1.0;
            case MEDIUM -> 0.9;
            case LOW -> 0.75;
        };
    }

    private static double fit(CampType campType, Map<Barrier, Double> barrierShares) {
        double mappedShareTotal = 0.0;
        for (Barrier barrier : Barrier.values()) {
            if (campTypeFor(barrier) == campType) {
                Double share = barrierShares.get(barrier);
                if (share != null) {
                    mappedShareTotal += share;
                }
            }
        }
        return Math.min(1.0, mappedShareTotal);
    }

    private static CampType campTypeFor(Barrier barrier) {
        if (barrier == null) {
            return null;
        }
        return switch (barrier) {
            case COST -> CampType.FREE_SCREENING;
            case DISTANCE, DISTANCE_TRANSPORT, NO_FACILITY, LONG_WAIT ->
                    CampType.GENERAL_MOBILE;
            case TRANSPORT -> null;
            case LANGUAGE, DONT_KNOW_WHERE, FEAR_STIGMA -> CampType.AWARENESS_OUTREACH;
            case OTHER -> null;
        };
    }

    private static List<String> reasons(
            LocalityPlanningInput input,
            CampType campType,
            boolean cooldownApplied
    ) {
        List<String> reasons = new ArrayList<>();
        reasons.add(String.format(
                Locale.ROOT,
                "Estimated unmet need is %.1f%% with %s confidence.",
                input.smoothedRate() * 100.0,
                input.confidence().name().toLowerCase(Locale.ROOT)
        ));

        List<Map.Entry<Barrier, Double>> topBarriers = input.barrierShares().entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                .sorted(Map.Entry.<Barrier, Double>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(entry -> entry.getKey().name()))
                .limit(2)
                .toList();
        if (topBarriers.isEmpty()) {
            reasons.add("No barrier-share data is available.");
        } else {
            String barriers = topBarriers.stream()
                    .map(entry -> String.format(
                            Locale.ROOT,
                            "%s (%.1f%%)",
                            barrierLabel(entry.getKey()),
                            entry.getValue() * 100.0
                    ))
                    .collect(Collectors.joining(", "));
            reasons.add((topBarriers.size() == 1 ? "Top barrier: " : "Top barriers: ")
                    + barriers + ".");
        }

        if (input.nearestVerifiedFacilityKm() == null) {
            reasons.add("Distance to the nearest verified facility is unavailable.");
        } else {
            reasons.add(String.format(
                    Locale.ROOT,
                    "The nearest verified facility is %.1f km away.",
                    input.nearestVerifiedFacilityKm()
            ));
        }

        if (input.population() == null) {
            reasons.add("Population is unknown.");
        } else if (input.populationYear() == null) {
            reasons.add(String.format(
                    Locale.ROOT,
                    "Estimated population is approximately %,d.",
                    input.population()
            ));
        } else {
            reasons.add(String.format(
                    Locale.ROOT,
                    "Estimated population is %,d (approximately, census %d).",
                    input.population(),
                    input.populationYear()
            ));
        }

        if (cooldownApplied) {
            reasons.add(String.format(
                    Locale.ROOT,
                    "A recent %s camp is within the cooldown window; a 0.3 cooldown factor was applied.",
                    campType.name().toLowerCase(Locale.ROOT).replace('_', ' ')
            ));
        }
        return List.copyOf(reasons);
    }

    private static String barrierLabel(Barrier barrier) {
        return switch (barrier) {
            case COST -> "cost";
            case DISTANCE -> "distance";
            case TRANSPORT -> "transportation";
            case DISTANCE_TRANSPORT -> "distance or transportation";
            case NO_FACILITY -> "lack of nearby facilities";
            case LONG_WAIT -> "long wait times";
            case LANGUAGE -> "language barriers";
            case DONT_KNOW_WHERE -> "not knowing where to seek care";
            case FEAR_STIGMA -> "fear or stigma";
            case OTHER -> "other barriers";
        };
    }

    private record Candidate(
            String locality,
            CampType campType,
            double priority,
            List<String> reasons
    ) {}
}
