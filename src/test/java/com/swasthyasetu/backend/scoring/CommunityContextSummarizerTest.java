package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.KnowsFreeServices;
import com.swasthyasetu.backend.NearbyFacility;
import com.swasthyasetu.backend.SupportPreference;
import com.swasthyasetu.backend.TravelTimeBand;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CommunityContextSummarizerTest {

    private final CommunityContextSummarizer summarizer =
            new CommunityContextSummarizer();

    @Test
    void summarizesAwarenessSupportFacilitiesAndTravelWithoutWeighting() {
        CommunityContext summary = summarizer.summarize(List.of(
                input(KnowsFreeServices.NO, SupportPreference.FREE_CHECKUP_CAMPS,
                        Set.of(NearbyFacility.GOVERNMENT_HOSPITAL, NearbyFacility.PHC),
                        TravelTimeBand.UNDER_15, 99),
                input(KnowsFreeServices.NOT_SURE, SupportPreference.FREE_CHECKUP_CAMPS,
                        Set.of(NearbyFacility.PHC),
                        TravelTimeBand.UNKNOWN, 30),
                input(KnowsFreeServices.YES, SupportPreference.FREE_CHECKUP_CAMPS,
                        Set.of(NearbyFacility.GOVERNMENT_HOSPITAL),
                        null, 45),
                input(KnowsFreeServices.NO, SupportPreference.AFFORDABLE_MEDICINES,
                        Set.of(NearbyFacility.NONE_NEARBY),
                        TravelTimeBand.FROM_15_TO_30, 600),
                input(KnowsFreeServices.YES, SupportPreference.AFFORDABLE_MEDICINES,
                        Set.of(NearbyFacility.PRIVATE_HOSPITAL_CLINIC),
                        TravelTimeBand.FROM_31_TO_60, 100),
                input(KnowsFreeServices.NO, SupportPreference.AWARENESS_PROGRAMS,
                        Set.of(NearbyFacility.NOT_SURE),
                        TravelTimeBand.OVER_60, 5),
                input(null, SupportPreference.MOBILE_MEDICAL_CAMPS,
                        Set.of(), null, null)
        ), 5);

        assertEquals(7, summary.respondentCount());
        assertEquals(LocalityNeed.Status.OK, summary.status());
        assertEquals(2.0 / 3.0, summary.awarenessGapShare(), 0.000001);
        assertEquals(List.of(
                        new SupportRequestShare(SupportPreference.FREE_CHECKUP_CAMPS, 3.0 / 7.0),
                        new SupportRequestShare(
                                SupportPreference.AFFORDABLE_MEDICINES, 2.0 / 7.0),
                        new SupportRequestShare(
                                SupportPreference.AWARENESS_PROGRAMS, 1.0 / 7.0)
                ),
                summary.topSupportRequests());
        assertEquals(2.0 / 6.0,
                summary.reportedFacilities().get(NearbyFacility.GOVERNMENT_HOSPITAL),
                0.000001);
        assertEquals(2.0 / 6.0,
                summary.reportedFacilities().get(NearbyFacility.PHC),
                0.000001);
        assertEquals(0.0, summary.reportedFacilities().get(NearbyFacility.CHC), 0.000001);
        assertEquals(1.0 / 6.0,
                summary.reportedFacilities().get(NearbyFacility.PRIVATE_HOSPITAL_CLINIC),
                0.000001);
        assertEquals(1.0 / 6.0,
                summary.reportedFacilities().get(NearbyFacility.NOT_SURE),
                0.000001);
        assertEquals(1.0 / 6.0, summary.noFacilityReportedShare(), 0.000001);
        assertEquals(226.0 / 6.0, summary.avgTravelMinutes(), 0.000001);
    }

    @Test
    void masksAllAggregatesBelowPrivacyThreshold() {
        CommunityContext summary = summarizer.summarize(List.of(
                input(KnowsFreeServices.NO, SupportPreference.FREE_CHECKUP_CAMPS,
                        Set.of(NearbyFacility.PHC), TravelTimeBand.UNDER_15, null),
                input(KnowsFreeServices.YES, SupportPreference.AWARENESS_PROGRAMS,
                        Set.of(NearbyFacility.NONE_NEARBY), null, 45)
        ), 3);

        assertEquals(2, summary.respondentCount());
        assertEquals(LocalityNeed.Status.INSUFFICIENT_DATA, summary.status());
        assertNull(summary.awarenessGapShare());
        assertEquals(List.of(), summary.topSupportRequests());
        assertEquals(java.util.Map.of(), summary.reportedFacilities());
        assertNull(summary.noFacilityReportedShare());
        assertNull(summary.avgTravelMinutes());
    }

    private static CommunityContextInput input(
            KnowsFreeServices knowsFreeServices,
            SupportPreference supportPreference,
            Set<NearbyFacility> nearbyFacilities,
            TravelTimeBand travelTimeBand,
            Integer travelMinutes
    ) {
        return new CommunityContextInput(
                knowsFreeServices,
                supportPreference,
                nearbyFacilities,
                travelTimeBand,
                travelMinutes
        );
    }
}
