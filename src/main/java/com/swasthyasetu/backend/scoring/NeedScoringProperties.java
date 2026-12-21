package com.swasthyasetu.backend.scoring;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.scoring")
public class NeedScoringProperties {
    private int halfLifeDays = 90;
    private double priorStrength = 5;
    private double fallbackPrior = 0.30;
    private int minResponses = 1;
    private double confidenceHighN = 30;
    private double confidenceMediumN = 15;

    public int getHalfLifeDays() { return halfLifeDays; }
    public void setHalfLifeDays(int halfLifeDays) { this.halfLifeDays = halfLifeDays; }
    public double getPriorStrength() { return priorStrength; }
    public void setPriorStrength(double priorStrength) { this.priorStrength = priorStrength; }
    public double getFallbackPrior() { return fallbackPrior; }
    public void setFallbackPrior(double fallbackPrior) { this.fallbackPrior = fallbackPrior; }
    public int getMinResponses() { return minResponses; }
    public void setMinResponses(int minResponses) { this.minResponses = minResponses; }
    public double getConfidenceHighN() { return confidenceHighN; }
    public void setConfidenceHighN(double confidenceHighN) { this.confidenceHighN = confidenceHighN; }
    public double getConfidenceMediumN() { return confidenceMediumN; }
    public void setConfidenceMediumN(double confidenceMediumN) { this.confidenceMediumN = confidenceMediumN; }
}
