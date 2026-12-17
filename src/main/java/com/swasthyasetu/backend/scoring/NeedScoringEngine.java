package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class NeedScoringEngine {

    private final NeedScoringProperties properties;

    public NeedScoringEngine(NeedScoringProperties properties) {
        this.properties = properties;
    }

    public LocalityNeed compute(List<ScoringInput> inputs, Instant now, double prior) {
        int count = inputs == null ? 0 : inputs.size();
        if (count < properties.getMinResponses()) {
            return new LocalityNeed(
                    LocalityNeed.Status.INSUFFICIENT_DATA,
                    count,
                    null, null, null, null, null, null, null, null, null
            );
        }

        double s = 0;
        double n = 0;
        double weightedTravelNumerator = 0;
        double weightedTravelDenominator = 0;
        Map<Barrier, Double> barrierNumerators = new EnumMap<>(Barrier.class);
        for (Barrier barrier : Barrier.values()) {
            barrierNumerators.put(barrier, 0.0);
        }

        for (ScoringInput input : inputs) {
            double ageDays = Math.max(0,
                    Duration.between(input.createdAt(), now).toMillis() / 86_400_000.0);
            double weight = Math.pow(0.5, ageDays / properties.getHalfLifeDays());
            double unmetWeight = unmetWeight(input.careOutcome());
            n += weight;
            s += weight * unmetWeight;
            if (input.travelMinutes() != null) {
                weightedTravelNumerator += weight * input.travelMinutes();
                weightedTravelDenominator += weight;
            }
            if (input.barriers() != null) {
                for (Barrier barrier : input.barriers()) {
                    barrierNumerators.merge(barrier, weight * unmetWeight, Double::sum);
                }
            }
        }

        double raw = n == 0 ? 0 : s / n;
        double smoothed = (s + properties.getPriorStrength() * prior)
                / (n + properties.getPriorStrength());

        double z = 1.96;
        double denominator = 1 + z * z / n;
        double center = (raw + z * z / (2 * n)) / denominator;
        double half = z * Math.sqrt(raw * (1 - raw) / n + z * z / (4 * n * n)) / denominator;
        double ciLow = clamp(center - half);
        double ciHigh = clamp(center + half);

        LocalityNeed.Confidence confidence =
                n >= properties.getConfidenceHighN() ? LocalityNeed.Confidence.HIGH
                        : n >= properties.getConfidenceMediumN() ? LocalityNeed.Confidence.MEDIUM
                        : LocalityNeed.Confidence.LOW;
        double bandScore = smoothed * 100;
        LocalityNeed.Band band = bandScore < 20 ? LocalityNeed.Band.LOW
                : bandScore < 40 ? LocalityNeed.Band.MODERATE
                : bandScore < 60 ? LocalityNeed.Band.HIGH
                : LocalityNeed.Band.CRITICAL;

        double finalS = s;
        Map<Barrier, Double> barrierShares = new LinkedHashMap<>();
        barrierNumerators.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .forEach(entry -> barrierShares.put(
                        entry.getKey(),
                        finalS == 0 ? 0 : entry.getValue() / finalS
                ));

        Double avgTravel = weightedTravelDenominator == 0 ? null
                : weightedTravelNumerator / weightedTravelDenominator;
        return new LocalityNeed(
                LocalityNeed.Status.OK,
                count,
                n,
                raw,
                smoothed,
                ciLow,
                ciHigh,
                confidence,
                band,
                barrierShares,
                avgTravel
        );
    }

    private static double unmetWeight(CareOutcome outcome) {
        if (outcome == CareOutcome.NOT_RECEIVED) return 1.0;
        if (outcome == CareOutcome.DELAYED) return 0.5;
        return 0.0;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
