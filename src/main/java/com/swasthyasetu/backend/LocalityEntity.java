package com.swasthyasetu.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "localities")
public class LocalityEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    private Double latitude;
    private Double longitude;
    private Integer population;
    private Integer populationYear;
    private Double catchmentRadiusKm;
    private boolean demoData = false;
    private boolean active = true;

    public LocalityEntity() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public Integer getPopulation() { return population; }
    public void setPopulation(Integer population) { this.population = population; }
    public Integer getPopulationYear() { return populationYear; }
    public void setPopulationYear(Integer populationYear) {
        this.populationYear = populationYear;
    }
    public Double getCatchmentRadiusKm() { return catchmentRadiusKm; }
    public void setCatchmentRadiusKm(Double catchmentRadiusKm) {
        this.catchmentRadiusKm = catchmentRadiusKm;
    }
    public boolean isDemoData() { return demoData; }
    public void setDemoData(boolean demoData) { this.demoData = demoData; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
