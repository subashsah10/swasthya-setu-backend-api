package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.SurveyEntity;

import java.time.Instant;
import java.time.LocalDateTime;

public record SurveyAdminView(
        Long id,
        String submissionRef,
        String locality,
        String problem,
        String supportNeeded,
        String severity,
        String feedback,
        String status,
        String reviewStatus,
        String resolutionNote,
        Instant createdAt,
        LocalDateTime resolvedAt,
        Boolean demoData,
        String accessibilityRating,
        String affordabilityRating,
        String transportationRating,
        String awarenessRating
) {
    public static SurveyAdminView from(SurveyEntity survey) {
        return new SurveyAdminView(
                survey.getId(),
                survey.getSubmissionRef(),
                survey.getLocality(),
                survey.getProblem(),
                survey.getSupportNeeded(),
                survey.getSeverity(),
                survey.getFeedback(),
                survey.getStatus(),
                survey.getReviewStatus(),
                survey.getResolutionNote(),
                survey.getCreatedAt(),
                survey.getResolvedAt(),
                survey.getDemoData(),
                survey.getAccessibilityRating(),
                survey.getAffordabilityRating(),
                survey.getTransportationRating(),
                survey.getAwarenessRating()
        );
    }
}
