package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.KnowsFreeServices;
import com.swasthyasetu.backend.NearbyFacility;
import com.swasthyasetu.backend.SupportPreference;
import com.swasthyasetu.backend.TravelTimeBand;

import java.util.Set;

public record CommunityContextInput(
        KnowsFreeServices knowsFreeServices,
        SupportPreference supportPreference,
        Set<NearbyFacility> nearbyFacilities,
        TravelTimeBand travelTimeBand,
        Integer travelMinutes
) {
    public CommunityContextInput {
        nearbyFacilities = nearbyFacilities == null ? Set.of() : Set.copyOf(nearbyFacilities);
    }
}
