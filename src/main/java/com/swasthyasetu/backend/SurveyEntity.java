package com.swasthyasetu.backend;

import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;

import java.time.LocalDateTime;
import java.time.Instant;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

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
    @Column(name = "schema_version", nullable = false)
    private Integer schemaVersion = 1;
    @Column(name = "needed_care")
    private Boolean neededCare;
    @Enumerated(EnumType.STRING)
    @Column(name = "care_outcome", length = 20)
    private CareOutcome careOutcome;
    @Column(name = "travel_minutes")
    private Integer travelMinutes;
    @Enumerated(EnumType.STRING)
    @Column(name = "travel_time_band", length = 20)
    private TravelTimeBand travelTimeBand;
    @Enumerated(EnumType.STRING)
    @Column(name = "support_preference", length = 30)
    private SupportPreference supportPreference;
    @Enumerated(EnumType.STRING)
    @Column(name = "knows_free_services", length = 10)
    private KnowsFreeServices knowsFreeServices;
    @Column(name = "client_submission_id", length = 64)
    private String clientSubmissionId;
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "survey_barriers", joinColumns = @JoinColumn(name = "survey_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "barrier", nullable = false, length = 30)
    @BatchSize(size = 64)
    private Set<Barrier> barriers = new HashSet<>();
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "survey_nearby_facilities",
            joinColumns = @JoinColumn(name = "survey_id")
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "facility_type", nullable = false, length = 30)
    @BatchSize(size = 64)
    private Set<NearbyFacility> nearbyFacilities = new HashSet<>();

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

    public Integer getSchemaVersion() { return schemaVersion == null ? 1 : schemaVersion; }
    public void setSchemaVersion(Integer schemaVersion) {
        this.schemaVersion = schemaVersion == null ? 1 : schemaVersion;
    }

    public Boolean getNeededCare() { return neededCare; }
    public void setNeededCare(Boolean neededCare) { this.neededCare = neededCare; }

    public CareOutcome getCareOutcome() { return careOutcome; }
    public void setCareOutcome(CareOutcome careOutcome) { this.careOutcome = careOutcome; }

    public Integer getTravelMinutes() { return travelMinutes; }
    public void setTravelMinutes(Integer travelMinutes) { this.travelMinutes = travelMinutes; }

    public TravelTimeBand getTravelTimeBand() { return travelTimeBand; }
    public void setTravelTimeBand(TravelTimeBand travelTimeBand) {
        this.travelTimeBand = travelTimeBand;
    }

    public SupportPreference getSupportPreference() { return supportPreference; }
    public void setSupportPreference(SupportPreference supportPreference) {
        this.supportPreference = supportPreference;
    }

    public KnowsFreeServices getKnowsFreeServices() { return knowsFreeServices; }
    public void setKnowsFreeServices(KnowsFreeServices knowsFreeServices) {
        this.knowsFreeServices = knowsFreeServices;
    }

    public String getClientSubmissionId() { return clientSubmissionId; }
    public void setClientSubmissionId(String clientSubmissionId) {
        this.clientSubmissionId = clientSubmissionId;
    }

    public Set<Barrier> getBarriers() { return barriers; }
    public void setBarriers(Set<Barrier> barriers) {
        this.barriers = barriers == null ? new HashSet<>() : barriers;
    }

    public Set<NearbyFacility> getNearbyFacilities() { return nearbyFacilities; }
    public void setNearbyFacilities(Set<NearbyFacility> nearbyFacilities) {
        this.nearbyFacilities = nearbyFacilities == null
                ? new HashSet<>()
                : nearbyFacilities;
    }
}
