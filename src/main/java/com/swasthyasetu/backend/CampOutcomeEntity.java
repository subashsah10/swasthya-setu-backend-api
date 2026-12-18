package com.swasthyasetu.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "camp_outcomes")
public class CampOutcomeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "camp_id", nullable = false, unique = true)
    private Long campId;

    @Column(nullable = false)
    private Integer attendees;

    @Column(nullable = false)
    private Integer referrals = 0;

    @Column(name = "services_delivered", length = 500)
    private String servicesDelivered;

    @Column(length = 1000)
    private String notes;

    @Column(name = "reported_by", nullable = false, length = 255)
    private String reportedBy;

    @Column(name = "reported_at", nullable = false)
    private Instant reportedAt;

    @PrePersist
    void setReportedAtIfAbsent() {
        if (reportedAt == null) {
            reportedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCampId() { return campId; }
    public void setCampId(Long campId) { this.campId = campId; }
    public Integer getAttendees() { return attendees; }
    public void setAttendees(Integer attendees) { this.attendees = attendees; }
    public Integer getReferrals() { return referrals; }
    public void setReferrals(Integer referrals) { this.referrals = referrals; }
    public String getServicesDelivered() { return servicesDelivered; }
    public void setServicesDelivered(String servicesDelivered) {
        this.servicesDelivered = servicesDelivered;
    }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getReportedBy() { return reportedBy; }
    public void setReportedBy(String reportedBy) { this.reportedBy = reportedBy; }
    public Instant getReportedAt() { return reportedAt; }
    public void setReportedAt(Instant reportedAt) { this.reportedAt = reportedAt; }
}
