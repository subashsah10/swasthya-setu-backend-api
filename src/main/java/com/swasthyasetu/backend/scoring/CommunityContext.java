package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.NearbyFacility;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record CommunityContext(
        int respondentCount,
        LocalityNeed.Status status,
        Double awarenessGapShare,
        List<SupportRequestShare> topSupportRequests,
        Map<NearbyFacility, Double> reportedFacilities,
        Double noFacilityReportedShare,
        Double avgTravelMinutes
) {
    public CommunityContext {
        topSupportRequests = List.copyOf(topSupportRequests);
        reportedFacilities = Map.copyOf(new LinkedHashMap<>(reportedFacilities));
    }
}
