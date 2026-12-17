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

    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    @Column(name = "smoothed_rate")
    private Double smoothedRate;
    @Column(name = "raw_rate")
    private Double rawRate;

    @Column(name = "effective_n", nullable = false)
    private Double effectiveN;

    @Column(name = "response_count", nullable = false)
    private Integer responseCount;

    @Column(name = "ci_low")
    private Double ciLow;
    @Column(name = "ci_high")
    private Double ciHigh;

    @Column(name = "demo_data", nullable = false)
    private boolean demoData;

    @Column(name = "created_at", nullable = false)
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
