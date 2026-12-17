package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.Barrier;

import java.util.Map;

public record LocalityNeed(
        Status status,
        Integer count,
        Double effectiveN,
        Double rawRate,
        Double smoothedRate,
        Double ciLow,
        Double ciHigh,
        Confidence confidence,
        Band band,
        Map<Barrier, Double> barrierShares,
        Double avgTravelMinutes
) {
    public enum Status { OK, INSUFFICIENT_DATA }
    public enum Confidence { HIGH, MEDIUM, LOW }
    public enum Band { LOW, MODERATE, HIGH, CRITICAL }
}
