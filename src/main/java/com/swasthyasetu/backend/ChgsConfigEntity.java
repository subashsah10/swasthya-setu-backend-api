package com.swasthyasetu.backend;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "chgs_config")
public class ChgsConfigEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Integer needsWeight = 25;
    private Integer accessibilityWeight = 20;
    private Integer affordabilityWeight = 20;
    private Integer transportationWeight = 15;
    private Integer resourceAvailabilityWeight = 15;
    private Integer awarenessWeight = 5;
    private Integer minResponseThreshold = 3;
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void updateTimestamp() {
        updatedAt = Instant.now();
    }

    public ChgsConfigEntity() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getNeedsWeight() { return needsWeight; }
    public void setNeedsWeight(Integer needsWeight) { this.needsWeight = needsWeight; }
    public Integer getAccessibilityWeight() { return accessibilityWeight; }
    public void setAccessibilityWeight(Integer accessibilityWeight) {
        this.accessibilityWeight = accessibilityWeight;
    }
    public Integer getAffordabilityWeight() { return affordabilityWeight; }
    public void setAffordabilityWeight(Integer affordabilityWeight) {
        this.affordabilityWeight = affordabilityWeight;
    }
    public Integer getTransportationWeight() { return transportationWeight; }
    public void setTransportationWeight(Integer transportationWeight) {
        this.transportationWeight = transportationWeight;
    }
    public Integer getResourceAvailabilityWeight() { return resourceAvailabilityWeight; }
    public void setResourceAvailabilityWeight(Integer resourceAvailabilityWeight) {
        this.resourceAvailabilityWeight = resourceAvailabilityWeight;
    }
    public Integer getAwarenessWeight() { return awarenessWeight; }
    public void setAwarenessWeight(Integer awarenessWeight) {
        this.awarenessWeight = awarenessWeight;
    }
    public Integer getMinResponseThreshold() { return minResponseThreshold; }
    public void setMinResponseThreshold(Integer minResponseThreshold) {
        this.minResponseThreshold = minResponseThreshold;
    }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
