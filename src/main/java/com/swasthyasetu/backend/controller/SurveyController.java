package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/surveys")
public class SurveyController {

    private static final int MAX_SUBMISSIONS_PER_MINUTE = 20;
    private static final long DUPLICATE_WINDOW_SECONDS = 30;
    private static final Map<String, ArrayDeque<Instant>> SUBMISSIONS_BY_IP =
            new ConcurrentHashMap<>();
    private static final Map<String, Instant> RECENT_SUBMISSIONS =
            new ConcurrentHashMap<>();

    private static final Set<String> VALID_STATUSES =
            Set.of("OPEN", "IN_PROGRESS", "RESOLVED");

    @Autowired
    private SurveyRepository surveyRepository;

    @Autowired
    private AuthService authService;

    @PostMapping
    public ResponseEntity<?> receiveSurvey(
            @RequestBody SurveyEntity report,
            HttpServletRequest request
    ) {
        Instant now = Instant.now();
        if (!allowSubmission(request.getRemoteAddr(), now)) {
            return ResponseEntity.status(429).body(
                    Map.of("error", "Submission limit exceeded; try again in a minute")
            );
        }

        String fingerprint = fingerprint(report);
        synchronized (RECENT_SUBMISSIONS) {
            Instant previousSubmission = RECENT_SUBMISSIONS.get(fingerprint);
            if (previousSubmission != null
                    && previousSubmission.isAfter(
                            now.minusSeconds(DUPLICATE_WINDOW_SECONDS)
                    )) {
                return ResponseEntity.status(409).body(
                        Map.of("error", "An identical survey was submitted recently")
                );
            }

            surveyRepository.save(report);
            RECENT_SUBMISSIONS.put(fingerprint, now);
        }

        System.out.println("========================================");
        System.out.println("SAVED PERMANENTLY TO POSTGRESQL DATABASE!");
        System.out.println("Locality: " + report.getLocality());
        System.out.println("Problem: " + report.getProblem());
        System.out.println("========================================");

        return ResponseEntity.ok("Survey successfully recorded in PostgreSQL database.");
    }

    @GetMapping
    public ResponseEntity<List<SurveyEntity>> getAllSurveys() {
        return ResponseEntity.ok(surveyRepository.findAll());
    }

    @PostMapping("/{id}/flag")
    public ResponseEntity<?> flagSurvey(@PathVariable Long id) {
        Optional<SurveyEntity> survey = surveyRepository.findById(id);
        if (survey.isEmpty()) return ResponseEntity.notFound().build();

        SurveyEntity entity = survey.get();
        entity.setReviewStatus("FLAGGED");
        surveyRepository.save(entity);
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

    private static boolean allowSubmission(String ipAddress, Instant now) {
        String key = ipAddress == null || ipAddress.isBlank() ? "unknown" : ipAddress;
        synchronized (SUBMISSIONS_BY_IP) {
            Instant cutoff = now.minusSeconds(60);
            SUBMISSIONS_BY_IP.entrySet().removeIf(entry -> {
                ArrayDeque<Instant> requests = entry.getValue();
                synchronized (requests) {
                    requests.removeIf(timestamp -> timestamp.isBefore(cutoff));
                    return requests.isEmpty();
                }
            });
            ArrayDeque<Instant> requests = SUBMISSIONS_BY_IP.computeIfAbsent(
                    key,
                    ignored -> new ArrayDeque<>()
            );
            synchronized (requests) {
                while (!requests.isEmpty() && requests.peekFirst().isBefore(cutoff)) {
                    requests.removeFirst();
                }
                if (requests.size() >= MAX_SUBMISSIONS_PER_MINUTE) return false;
                requests.addLast(now);
            }

            RECENT_SUBMISSIONS.entrySet().removeIf(entry ->
                    entry.getValue().isBefore(now.minusSeconds(DUPLICATE_WINDOW_SECONDS))
            );
            return true;
        }
    }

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