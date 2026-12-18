package com.swasthyasetu.backend.planning;

import java.util.List;

public record CampPlanningResult(
        List<CampRecommendation> recommendations,
        List<String> assumptions
) {
    public CampPlanningResult {
        recommendations = List.copyOf(recommendations);
        assumptions = List.copyOf(assumptions);
    }
}
