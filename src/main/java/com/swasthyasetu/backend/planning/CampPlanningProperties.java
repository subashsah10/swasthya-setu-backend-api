package com.swasthyasetu.backend.planning;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.planning")
public class CampPlanningProperties {
    private int cooldownDays = 60;
    private double maxFacilityKm = 20.0;

    public int getCooldownDays() { return cooldownDays; }
    public void setCooldownDays(int cooldownDays) { this.cooldownDays = cooldownDays; }
    public double getMaxFacilityKm() { return maxFacilityKm; }
    public void setMaxFacilityKm(double maxFacilityKm) {
        this.maxFacilityKm = maxFacilityKm;
    }
}
