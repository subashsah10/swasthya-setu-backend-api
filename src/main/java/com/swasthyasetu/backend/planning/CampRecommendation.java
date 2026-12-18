package com.swasthyasetu.backend.planning;

import com.swasthyasetu.backend.CampType;

import java.util.List;

public record CampRecommendation(
        String locality,
        CampType campType,
        double priority,
        List<String> reasons
) {
    public CampRecommendation {
        reasons = List.copyOf(reasons);
    }
}
