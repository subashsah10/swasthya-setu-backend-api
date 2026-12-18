package com.swasthyasetu.backend;

public enum TravelTimeBand {
    UNDER_15,
    FROM_15_TO_30,
    FROM_31_TO_60,
    OVER_60,
    UNKNOWN;

    public Integer representativeMinutes() {
        return switch (this) {
            case UNDER_15 -> 8;
            case FROM_15_TO_30 -> 23;
            case FROM_31_TO_60 -> 45;
            case OVER_60 -> 75;
            case UNKNOWN -> null;
        };
    }
}
