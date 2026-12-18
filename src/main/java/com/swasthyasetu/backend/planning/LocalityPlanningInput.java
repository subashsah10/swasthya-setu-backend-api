package com.swasthyasetu.backend.planning;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.scoring.LocalityNeed;

import java.util.Map;
import java.util.Set;

public record LocalityPlanningInput(
        String name,
        Double lat,
        Double lon,
        LocalityNeed.Status status,
        Double smoothedRate,
        LocalityNeed.Confidence confidence,
        Map<Barrier, Double> barrierShares,
        Integer population,
        Integer populationYear,
        Double nearestVerifiedFacilityKm,
        Set<CampType> recentCampTypes
) {
    public LocalityPlanningInput {
        barrierShares = barrierShares == null ? Map.of() : Map.copyOf(barrierShares);
        recentCampTypes = recentCampTypes == null ? Set.of() : Set.copyOf(recentCampTypes);
    }
}
