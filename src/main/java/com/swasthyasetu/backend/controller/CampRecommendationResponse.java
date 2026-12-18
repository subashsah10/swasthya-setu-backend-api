package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.planning.CampRecommendation;

import java.util.List;

public record CampRecommendationResponse(
        List<CampRecommendation> recommendations,
        List<String> assumptions
) {
    public CampRecommendationResponse {
        recommendations = List.copyOf(recommendations);
        assumptions = List.copyOf(assumptions);
    }
}
