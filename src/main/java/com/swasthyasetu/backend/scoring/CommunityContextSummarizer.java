package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.KnowsFreeServices;
import com.swasthyasetu.backend.NearbyFacility;
import com.swasthyasetu.backend.SupportPreference;
import com.swasthyasetu.backend.TravelTimeBand;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CommunityContextSummarizer {

    public CommunityContext summarize(
            List<CommunityContextInput> inputs,
            int minResponses
    ) {
        List<CommunityContextInput> respondents = inputs == null
                ? List.of()
                : inputs.stream().filter(java.util.Objects::nonNull).toList();
        int respondentCount = respondents.size();
        if (respondentCount < minResponses) {
            return new CommunityContext(
                    respondentCount,
                    LocalityNeed.Status.INSUFFICIENT_DATA,
                    null,
                    List.of(),
                    Map.of(),
                    null,
                    null
            );
        }

        List<CommunityContextInput> knowledgeAnswers = respondents.stream()
                .filter(input -> input.knowsFreeServices() != null)
                .toList();
        long awarenessGaps = knowledgeAnswers.stream()
                .filter(input -> input.knowsFreeServices() == KnowsFreeServices.NO
                        || input.knowsFreeServices() == KnowsFreeServices.NOT_SURE)
                .count();
        Double awarenessGapShare = knowledgeAnswers.isEmpty()
                ? null
                : (double) awarenessGaps / knowledgeAnswers.size();

        Map<SupportPreference, Long> supportCounts = new EnumMap<>(SupportPreference.class);
        long supportAnswers = 0;
        for (CommunityContextInput input : respondents) {
            if (input.supportPreference() != null) {
                supportCounts.merge(input.supportPreference(), 1L, Long::sum);
                supportAnswers++;
            }
        }
        List<SupportRequestShare> topSupportRequests = new ArrayList<>();
        if (supportAnswers > 0) {
            long totalSupportAnswers = supportAnswers;
            supportCounts.entrySet().stream()
                    .sorted(Map.Entry.<SupportPreference, Long>comparingByValue()
                            .reversed()
                            .thenComparing(entry -> entry.getKey().name()))
                    .limit(3)
                    .forEach(entry -> topSupportRequests.add(new SupportRequestShare(
                            entry.getKey(),
                            (double) entry.getValue() / totalSupportAnswers
                    )));
        }

        List<CommunityContextInput> facilityAnswers = respondents.stream()
                .filter(input -> !input.nearbyFacilities().isEmpty())
                .toList();
        Map<NearbyFacility, Double> reportedFacilities = new LinkedHashMap<>();
        Double noFacilityReportedShare = null;
        if (!facilityAnswers.isEmpty()) {
            for (NearbyFacility facility : NearbyFacility.values()) {
                long reports = facilityAnswers.stream()
                        .filter(input -> input.nearbyFacilities().contains(facility))
                        .count();
                reportedFacilities.put(facility, (double) reports / facilityAnswers.size());
            }
            long noFacilityReports = facilityAnswers.stream()
                    .filter(input -> input.nearbyFacilities().contains(NearbyFacility.NONE_NEARBY))
                    .count();
            noFacilityReportedShare = (double) noFacilityReports / facilityAnswers.size();
        }

        double travelTotal = 0.0;
        int travelAnswers = 0;
        for (CommunityContextInput input : respondents) {
            Integer minutes = input.travelTimeBand() == null
                    ? null
                    : input.travelTimeBand().representativeMinutes();
            if (minutes == null) {
                minutes = input.travelMinutes();
            }
            if (minutes != null) {
                travelTotal += minutes;
                travelAnswers++;
            }
        }
        Double avgTravelMinutes = travelAnswers == 0
                ? null
                : travelTotal / travelAnswers;

        return new CommunityContext(
                respondentCount,
                LocalityNeed.Status.OK,
                awarenessGapShare,
                topSupportRequests,
                reportedFacilities,
                noFacilityReportedShare,
                avgTravelMinutes
        );
    }
}
