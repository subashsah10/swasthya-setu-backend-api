package com.swasthyasetu.backend.controller;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SurveyRequest(
        @NotBlank @Size(max = 100) String locality,
        @NotBlank @Size(max = 200) String problem,
        @Size(max = 200) String supportNeeded,
        @Pattern(regexp = "(?i:Low|Medium|High)", message = "severity must be Low, Medium or High")
        String severity,
        @Size(max = 1000) String feedback,
        String timestamp,
        @Pattern(regexp = "(?i:LOW|MODERATE|MEDIUM|HIGH)", message = "invalid accessibilityRating")
        String accessibilityRating,
        @Pattern(regexp = "(?i:LOW|MODERATE|MEDIUM|HIGH)", message = "invalid affordabilityRating")
        String affordabilityRating,
        @Pattern(regexp = "(?i:LOW|MODERATE|MEDIUM|HIGH)", message = "invalid transportationRating")
        String transportationRating,
        @Pattern(regexp = "(?i:LOW|MODERATE|MEDIUM|HIGH)", message = "invalid awarenessRating")
        String awarenessRating
) {}
