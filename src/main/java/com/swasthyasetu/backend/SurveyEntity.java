package com.swasthyasetu.backend;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.Instant;
import java.security.SecureRandom;

@Entity
@Table(name = "surveys")
public class SurveyEntity {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String locality;
    private String problem;
    private String supportNeeded;
    private String severity;

    @Column(length = 1000)
    private String feedback;

    private String timestamp;
    private String status = "OPEN";
    private String resolutionNote;
    private LocalDateTime resolvedAt;
    @Column(unique = true)
    private String submissionRef;
    private String accessibilityRating;
    private String affordabilityRating;
    private String transportationRating;
    private String awarenessRating;
    private String reviewStatus = "APPROVED";
    private Boolean demoData = false;
    private Instant createdAt;

    // Default constructor required by JPA
    public SurveyEntity() {}

    @PrePersist
    protected void applyDefaults() {
        if (status == null || status.isBlank()) {
            status = "OPEN";
        }
        if (submissionRef == null || submissionRef.isBlank()) {
            byte[] randomBytes = new byte[4];
            SECURE_RANDOM.nextBytes(randomBytes);
            submissionRef = "SS-" + java.util.HexFormat.of()
                    .withUpperCase()
                    .formatHex(randomBytes);
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (reviewStatus == null || reviewStatus.isBlank()) {
            reviewStatus = "APPROVED";
        }
        if (demoData == null) {
            demoData = false;
        }
        String defaultRating = switch (severity == null ? "" : severity) {
            case "High" -> "HIGH";
            case "Medium" -> "MODERATE";
            case "Low" -> "LOW";
            default -> null;
        };
        if (accessibilityRating == null) accessibilityRating = defaultRating;
        if (affordabilityRating == null) affordabilityRating = defaultRating;
        if (transportationRating == null) transportationRating = defaultRating;
        if (awarenessRating == null) awarenessRating = defaultRating;
    }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getLocality() { return locality; }
    public void setLocality(String locality) { this.locality = locality; }

    public String getProblem() { return problem; }
    public void setProblem(String problem) { this.problem = problem; }

    public String getSupportNeeded() { return supportNeeded; }
    public void setSupportNeeded(String supportNeeded) { this.supportNeeded = supportNeeded; }

    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }

    public String getFeedback() { return feedback; }
    public void setFeedback(String feedback) { this.feedback = feedback; }

    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }

    public String getStatus() {
        return status == null || status.isBlank() ? "OPEN" : status;
    }

    public void setStatus(String status) { this.status = status; }

    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) {
        this.resolutionNote = resolutionNote;
    }

    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(LocalDateTime resolvedAt) {
        this.resolvedAt = resolvedAt;
    }

    public String getSubmissionRef() { return submissionRef; }
    public void setSubmissionRef(String submissionRef) {
        this.submissionRef = submissionRef;
    }

    public String getAccessibilityRating() { return accessibilityRating; }
    public void setAccessibilityRating(String accessibilityRating) {
        this.accessibilityRating = accessibilityRating;
    }

    public String getAffordabilityRating() { return affordabilityRating; }
    public void setAffordabilityRating(String affordabilityRating) {
        this.affordabilityRating = affordabilityRating;
    }

    public String getTransportationRating() { return transportationRating; }
    public void setTransportationRating(String transportationRating) {
        this.transportationRating = transportationRating;
    }

    public String getAwarenessRating() { return awarenessRating; }
    public void setAwarenessRating(String awarenessRating) {
        this.awarenessRating = awarenessRating;
    }

    public String getReviewStatus() {
        return reviewStatus == null || reviewStatus.isBlank()
                ? "APPROVED"
                : reviewStatus;
    }
    public void setReviewStatus(String reviewStatus) {
        this.reviewStatus = reviewStatus;
    }

    public Boolean getDemoData() { return demoData == null ? false : demoData; }
    public void setDemoData(Boolean demoData) { this.demoData = demoData; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
