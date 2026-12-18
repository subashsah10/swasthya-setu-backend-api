package com.swasthyasetu.backend.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CampRecommendationRequest(
        @NotNull @Min(1) @Max(10) Integer campsAvailable,
        Boolean includeDemo
) {}
