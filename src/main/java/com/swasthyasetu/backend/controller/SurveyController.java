package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.SubmissionGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Locale;

@RestController
@RequestMapping("/api/surveys")
public class SurveyController {

    private static final Logger log = LoggerFactory.getLogger(SurveyController.class);

    private static final Set<String> VALID_STATUSES =
            Set.of("OPEN", "IN_PROGRESS", "RESOLVED");

    private final SurveyRepository surveyRepository;
    private final AuthService authService;
    private final AuditService auditService;
    private final SubmissionGuard submissionGuard;

    public SurveyController(
            SurveyRepository surveyRepository,
            AuthService authService,
            AuditService auditService,
            SubmissionGuard submissionGuard
    ) {
        this.surveyRepository = surveyRepository;
        this.authService = authService;
        this.auditService = auditService;
        this.submissionGuard = submissionGuard;
    }

    @PostMapping
    public ResponseEntity<?> receiveSurvey(
            @Valid @RequestBody SurveyRequest requestBody,
            HttpServletRequest request
    ) {
        Instant now = Instant.now();
        if (!submissionGuard.allow(request.getRemoteAddr(), now)) {
            return ResponseEntity.status(429).body(
                    Map.of("error", "Submission limit exceeded; try again in a minute")
            );
        }

        SurveyEntity report = new SurveyEntity();
        report.setLocality(requestBody.locality());
        report.setProblem(requestBody.problem());
        report.setSupportNeeded(requestBody.supportNeeded());
        report.setSeverity(requestBody.severity());
        report.setFeedback(requestBody.feedback());
        report.setTimestamp(requestBody.timestamp());
        report.setAccessibilityRating(requestBody.accessibilityRating());
        report.setAffordabilityRating(requestBody.affordabilityRating());
        report.setTransportationRating(requestBody.transportationRating());
        report.setAwarenessRating(requestBody.awarenessRating());
        report.setReviewStatus("APPROVED");
        report.setDemoData(false);

        String fingerprint = fingerprint(report);
        if (submissionGuard.isDuplicate(fingerprint, now)) {
            return ResponseEntity.status(409).body(
                    Map.of("error", "An identical survey was submitted recently")
            );
        }

        SurveyEntity saved = surveyRepository.save(report);
        log.info("Survey submissionRef={} locality={}", saved.getSubmissionRef(), saved.getLocality());

        return ResponseEntity.ok("Survey successfully recorded in PostgreSQL database.");
    }

    @GetMapping
    public ResponseEntity<?> getAllSurveys(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader
    ) {
        if (!authService.requireRole(authorizationHeader, Set.of("NGO", "ADMIN"))) {
            return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        }
        return ResponseEntity.ok(surveyRepository.findAll().stream()
                .map(SurveyAdminView::from)
                .toList());
    }

    @PostMapping("/{id}/flag")
    public ResponseEntity<?> flagSurvey(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader
    ) {
        if (!authService.requireRole(authorizationHeader, Set.of("NGO", "ADMIN"))) {
            return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        }
        Optional<SurveyEntity> survey = surveyRepository.findById(id);
        if (survey.isEmpty()) return ResponseEntity.notFound().build();

        SurveyEntity entity = survey.get();
        entity.setReviewStatus("FLAGGED");
        surveyRepository.save(entity);
        auditService.record(
                authService.validateTokenAndGetClaims(authorizationHeader),
                "FLAG",
                "Survey",
                id,
                "Survey flagged"
        );
        return ResponseEntity.ok(Map.of("id", id, "reviewStatus", "FLAGGED"));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @RequestBody(required = false) StatusUpdateRequest request
    ) {
        if (!authService.requireRole(authorizationHeader, Set.of("NGO", "ADMIN"))) {
            return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        }

        if (request == null) {
            return ResponseEntity.badRequest().build();
        }

        String status = request.status();
        if (status == null || !VALID_STATUSES.contains(status)) {
            return ResponseEntity.badRequest().build();
        }

        Optional<SurveyEntity> survey = surveyRepository.findById(id);
        if (survey.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        SurveyEntity entity = survey.get();
        entity.setStatus(status);
        if ("RESOLVED".equals(status)) {
            if (request.resolutionNote() != null) {
                entity.setResolutionNote(request.resolutionNote().trim());
            }
            entity.setResolvedAt(LocalDateTime.now());
        } else {
            entity.setResolvedAt(null);
        }
        return ResponseEntity.ok(surveyRepository.save(entity));
    }

    public record StatusUpdateRequest(String status, String resolutionNote) {}

    private static String fingerprint(SurveyEntity report) {
        StringBuilder payload = new StringBuilder();
        for (String value : List.of(
                normalize(report.getLocality()).toLowerCase(Locale.ROOT),
                normalize(report.getProblem()),
                normalize(report.getSupportNeeded()),
                normalize(report.getFeedback())
        )) {
            payload.append(value.length()).append(':').append(value);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.toString().getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}