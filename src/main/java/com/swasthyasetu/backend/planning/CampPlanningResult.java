package com.swasthyasetu.backend.planning;

import java.util.List;

public record CampPlanningResult(
        List<CampRecommendation> recommendations,
        List<String> assumptions,
        List<String> nonCampNeeds
) {
    public CampPlanningResult {
        recommendations = List.copyOf(recommendations);
        assumptions = List.copyOf(assumptions);
        nonCampNeeds = List.copyOf(nonCampNeeds);
    }

    public CampPlanningResult(
            List<CampRecommendation> recommendations,
            List<String> assumptions
    ) {
        this(recommendations, assumptions, List.of());
    }
}
