package com.swasthyasetu.backend;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "need_snapshots")
public class NeedSnapshotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String locality;

    @Column(nullable = false)
    private LocalDate snapshotDate;

    private Double smoothedRate;
    private Double rawRate;

    @Column(nullable = false)
    private Double effectiveN;

    @Column(nullable = false)
    private Integer responseCount;

    private Double ciLow;
    private Double ciHigh;

    @Column(nullable = false)
    private boolean demoData;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void applyCreatedAt() {
        if (createdAt == null) createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getLocality() { return locality; }
    public void setLocality(String locality) { this.locality = locality; }
    public LocalDate getSnapshotDate() { return snapshotDate; }
    public void setSnapshotDate(LocalDate snapshotDate) { this.snapshotDate = snapshotDate; }
    public Double getSmoothedRate() { return smoothedRate; }
    public void setSmoothedRate(Double smoothedRate) { this.smoothedRate = smoothedRate; }
    public Double getRawRate() { return rawRate; }
    public void setRawRate(Double rawRate) { this.rawRate = rawRate; }
    public Double getEffectiveN() { return effectiveN; }
    public void setEffectiveN(Double effectiveN) { this.effectiveN = effectiveN; }
    public Integer getResponseCount() { return responseCount; }
    public void setResponseCount(Integer responseCount) { this.responseCount = responseCount; }
    public Double getCiLow() { return ciLow; }
    public void setCiLow(Double ciLow) { this.ciLow = ciLow; }
    public Double getCiHigh() { return ciHigh; }
    public void setCiHigh(Double ciHigh) { this.ciHigh = ciHigh; }
    public boolean isDemoData() { return demoData; }
    public void setDemoData(boolean demoData) { this.demoData = demoData; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
