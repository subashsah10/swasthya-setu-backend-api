package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.planning.CampPlanningProperties;
import com.swasthyasetu.backend.planning.CampPlanningResult;
import com.swasthyasetu.backend.planning.CampRecommendation;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.scoring.CommunityContext;
import com.swasthyasetu.backend.scoring.LocalityNeed;
import com.swasthyasetu.backend.scoring.SupportRequestShare;
import com.swasthyasetu.backend.SupportPreference;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CampPlanningServiceTest {

    @Test
    void calculatesHaversineDistanceToNearestVerifiedFacility() {
        LocalityEntity locality = locality("Origin", 0.0, 0.0, null, null);
        HealthcareResourceEntity facility =
                resource("One degree east", 0.0, 1.0, true, true, false);
        CampPlanningServiceFixture fixture = fixture(
                List.of(locality),
                List.of(view(locality, 0.5, Map.of(Barrier.COST, 1.0))),
                List.of(facility),
                List.of(),
                false
        );

        CampPlanningResult result = fixture.service().recommend(1, null);

        assertTrue(result.recommendations().get(0).reasons().stream()
                .anyMatch(reason -> reason.contains("111.2 km")));
    }

    @Test
    void safelyTreatsMissingLocalityOrResourceCoordinatesAsUnavailable() {
        LocalityEntity missingLocalityCoordinates =
                locality("Missing locality coordinates", null, null, null, null);
        LocalityEntity missingResourceCoordinates =
                locality("Missing resource coordinates", 12.0, 77.0, null, null);
        HealthcareResourceEntity resourceWithoutCoordinates =
                resource("No coordinates", null, 77.0, true, true, false);
        CampPlanningServiceFixture fixture = fixture(
                List.of(missingLocalityCoordinates, missingResourceCoordinates),
                List.of(
                        view(missingLocalityCoordinates, 0.5, Map.of(Barrier.COST, 1.0)),
                        view(missingResourceCoordinates, 0.5, Map.of(Barrier.COST, 1.0))
                ),
                List.of(resourceWithoutCoordinates),
                List.of(),
                false
        );

        List<CampRecommendation> recommendations =
                fixture.service().recommend(2, false).recommendations();

        assertEquals(2, recommendations.size());
        assertTrue(recommendations.stream()
                .flatMap(recommendation -> recommendation.reasons().stream())
                .filter(reason -> reason.equals(
                        "Distance to the nearest verified facility is unavailable."))
                .count() == 2);
    }

    @Test
    void cancelledCampDoesNotApplyCooldown() {
        LocalityEntity locality = locality("Cancelled", null, null, null, null);
        HealthCampEntity cancelled = camp(
                "Cancelled",
                "CANCELLED",
                CampType.FREE_SCREENING,
                LocalDate.now(ZoneOffset.UTC),
                CampStatus.CANCELLED,
                false
        );
        CampPlanningServiceFixture fixture = fixture(
                List.of(locality),
                List.of(view(locality, 0.5, Map.of(Barrier.COST, 1.0))),
                List.of(),
                List.of(cancelled),
                false
        );

        CampRecommendation recommendation =
                fixture.service().recommend(1, false).recommendations().get(0);

        assertEquals(0.5, recommendation.priority(), 0.000001);
        assertFalse(recommendation.reasons().stream()
                .anyMatch(reason -> reason.contains("cooldown factor")));
    }

    @Test
    void recentAndUpcomingNonCancelledCampsApplyCooldown() {
        LocalityEntity recentLocality = locality("Recent", null, null, null, null);
        LocalityEntity upcomingLocality = locality("Upcoming", null, null, null, null);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        HealthCampEntity recentCamp = camp(
                "recent",
                "Recent camp",
                CampType.FREE_SCREENING,
                today.minusDays(60),
                CampStatus.COMPLETED,
                false
        );
        HealthCampEntity upcomingCamp = camp(
                "UPCOMING",
                "Upcoming camp",
                CampType.FREE_SCREENING,
                today.plusDays(2),
                CampStatus.PLANNED,
                false
        );
        CampPlanningServiceFixture fixture = fixture(
                List.of(recentLocality, upcomingLocality),
                List.of(
                        view(recentLocality, 0.5, Map.of(Barrier.COST, 1.0)),
                        view(upcomingLocality, 0.5, Map.of(Barrier.COST, 1.0))
                ),
                List.of(),
                List.of(recentCamp, upcomingCamp),
                false
        );

        List<CampRecommendation> recommendations =
                fixture.service().recommend(2, false).recommendations();

        assertEquals(2, recommendations.size());
        assertTrue(recommendations.stream()
                .allMatch(recommendation -> Math.abs(recommendation.priority() - 0.15) < 0.000001));
        assertTrue(recommendations.stream()
                .allMatch(recommendation -> recommendation.reasons().stream()
                        .anyMatch(reason -> reason.contains("0.3 cooldown factor"))));
    }

    @Test
    void includeDemoControlsDemoFacilitiesAndCamps() {
        LocalityEntity locality = locality("Demo Filtering", 0.0, 0.0, null, null);
        HealthcareResourceEntity demoFacility =
                resource("Demo facility", 0.0, 0.0, true, true, true);
        HealthcareResourceEntity realFacility =
                resource("Real facility", 0.0, 1.0, true, true, false);
        HealthCampEntity demoCamp = camp(
                "Demo Filtering",
                "Demo camp",
                CampType.FREE_SCREENING,
                LocalDate.now(ZoneOffset.UTC),
                CampStatus.PLANNED,
                true
        );
        CampPlanningServiceFixture fixture = fixture(
                List.of(locality),
                List.of(view(locality, 0.5, Map.of(Barrier.COST, 1.0))),
                List.of(demoFacility, realFacility),
                List.of(demoCamp),
                false
        );

        CampRecommendation withoutDemo =
                fixture.service().recommend(1, false).recommendations().get(0);
        CampRecommendation withDemo =
                fixture.service().recommend(1, true).recommendations().get(0);

        assertEquals(1.0, withoutDemo.priority(), 0.000001);
        assertTrue(withoutDemo.reasons().stream()
                .anyMatch(reason -> reason.contains("111.2 km")));
        assertFalse(withoutDemo.reasons().stream()
                .anyMatch(reason -> reason.contains("cooldown factor")));
        assertEquals(0.15, withDemo.priority(), 0.000001);
        assertTrue(withDemo.reasons().stream()
                .anyMatch(reason -> reason.contains("0.0 km")));
        assertTrue(withDemo.reasons().stream()
                .anyMatch(reason -> reason.contains("cooldown factor")));
        verify(fixture.needAnalyticsService()).localities(false, null, null);
        verify(fixture.needAnalyticsService()).localities(true, null, null);
    }

    @Test
    void assumptionsCountUnknownPopulationsAndNoteCensusYears() {
        LocalityEntity unknownA = locality("Unknown A", null, null, null, null);
        LocalityEntity unknownB = locality("Unknown B", null, null, null, null);
        LocalityEntity known = locality("Known", null, null, 5000, 2011);
        CampPlanningServiceFixture fixture = fixture(
                List.of(unknownA, unknownB, known),
                List.of(
                        view(unknownA, 0.5, Map.of(Barrier.COST, 1.0)),
                        view(unknownB, 0.5, Map.of(Barrier.COST, 1.0)),
                        view(known, 0.5, Map.of(Barrier.COST, 1.0))
                ),
                List.of(),
                List.of(),
                false
        );

        List<String> assumptions = fixture.service().recommend(3, false).assumptions();

        assertTrue(assumptions.contains(
                "Population is unknown for 2 of 3 localities (treated as weight 1.0)."));
        assertTrue(assumptions.stream()
                .anyMatch(assumption -> assumption.contains("approximate census estimates")));
        assertTrue(assumptions.stream()
                .anyMatch(assumption -> assumption.contains("Haversine")
                        && assumption.contains("not routed travel time")));
    }

    @Test
    void passesCommunityContextIntoBlendedFitAndReportsBlendFallbackCounts() {
        LocalityEntity blended = locality("Blended", null, null, null, null);
        LocalityEntity fallback = locality("Fallback", null, null, null, null);
        CommunityContext context = new CommunityContext(
                5,
                LocalityNeed.Status.OK,
                null,
                List.of(
                        new SupportRequestShare(SupportPreference.MOBILE_MEDICAL_CAMPS, 0.25),
                        new SupportRequestShare(SupportPreference.BETTER_TRANSPORT, 0.20)
                ),
                Map.of(),
                null,
                null
        );
        CampPlanningServiceFixture fixture = fixture(
                List.of(blended, fallback),
                List.of(
                        view(blended, 0.8, Map.of(Barrier.DISTANCE, 0.5), context),
                        view(fallback, 0.7, Map.of(Barrier.DISTANCE, 0.5))
                ),
                List.of(),
                List.of(),
                false
        );

        CampPlanningResult result = fixture.service().recommend(2, false);

        assertEquals(0.32, result.recommendations().stream()
                .filter(recommendation -> recommendation.locality().equals("Blended"))
                .findFirst().orElseThrow().priority(), 0.000001);
        assertEquals(0.35, result.recommendations().stream()
                .filter(recommendation -> recommendation.locality().equals("Fallback"))
                .findFirst().orElseThrow().priority(), 0.000001);
        assertTrue(result.assumptions().contains(
                "Camp fit used 0.6 barrier / 0.4 Q7 preference blending for 1 localities "
                        + "and barrier-only fit for 1 localities."));
        assertTrue(result.assumptions().stream()
                .anyMatch(assumption -> assumption.contains("top three support requests")));
        assertTrue(result.nonCampNeeds().stream()
                .anyMatch(need -> need.contains("Blended")
                        && need.contains("better transportation")));
    }

    @Test
    void nullIncludeDemoUsesConfiguredDefault() {
        LocalityEntity locality = locality("Default", null, null, null, null);
        CampPlanningServiceFixture fixture = fixture(
                List.of(locality),
                List.of(view(locality, 0.5, Map.of(Barrier.COST, 1.0))),
                List.of(),
                List.of(),
                true
        );

        fixture.service().recommend(1, null);

        verify(fixture.needAnalyticsService()).localities(true, null, null);
    }

    private static CampPlanningServiceFixture fixture(
            List<LocalityEntity> localities,
            List<NeedAnalyticsService.LocalityNeedView> scoringViews,
            List<HealthcareResourceEntity> resources,
            List<HealthCampEntity> camps,
            boolean defaultIncludeDemo
    ) {
        NeedAnalyticsService needAnalyticsService = mock(NeedAnalyticsService.class);
        LocalityRepository localityRepository = mock(LocalityRepository.class);
        HealthcareResourceRepository resourceRepository =
                mock(HealthcareResourceRepository.class);
        HealthCampRepository campRepository = mock(HealthCampRepository.class);
        when(localityRepository.findByActiveTrue()).thenReturn(localities);
        when(needAnalyticsService.localities(anyBoolean(), isNull(), isNull()))
                .thenReturn(scoringViews);
        when(resourceRepository.findAll()).thenReturn(resources);
        when(campRepository.findAll()).thenReturn(camps);

        CampPlanningProperties properties = new CampPlanningProperties();
        properties.setCooldownDays(60);
        properties.setMaxFacilityKm(20.0);
        return new CampPlanningServiceFixture(
                new CampPlanningService(
                        needAnalyticsService,
                        localityRepository,
                        resourceRepository,
                        campRepository,
                        properties,
                        defaultIncludeDemo
                ),
                needAnalyticsService
        );
    }

    private static NeedAnalyticsService.LocalityNeedView view(
            LocalityEntity locality,
            double rate,
            Map<Barrier, Double> barrierShares
    ) {
        return view(locality, rate, barrierShares, null);
    }

    private static NeedAnalyticsService.LocalityNeedView view(
            LocalityEntity locality,
            double rate,
            Map<Barrier, Double> barrierShares,
            CommunityContext context
    ) {
        LocalityNeed need = new LocalityNeed(
                LocalityNeed.Status.OK,
                5,
                5.0,
                rate,
                rate,
                null,
                null,
                LocalityNeed.Confidence.HIGH,
                LocalityNeed.Band.HIGH,
                barrierShares,
                null
        );
        return new NeedAnalyticsService.LocalityNeedView(
                locality.getName(),
                locality.getLatitude(),
                locality.getLongitude(),
                need,
                context
        );
    }

    private static LocalityEntity locality(
            String name,
            Double latitude,
            Double longitude,
            Integer population,
            Integer populationYear
    ) {
        LocalityEntity locality = new LocalityEntity();
        locality.setName(name);
        locality.setLatitude(latitude);
        locality.setLongitude(longitude);
        locality.setPopulation(population);
        locality.setPopulationYear(populationYear);
        locality.setActive(true);
        return locality;
    }

    private static HealthcareResourceEntity resource(
            String name,
            Double latitude,
            Double longitude,
            boolean verified,
            boolean active,
            boolean demoData
    ) {
        HealthcareResourceEntity resource = new HealthcareResourceEntity();
        resource.setName(name);
        resource.setLatitude(latitude);
        resource.setLongitude(longitude);
        resource.setVerified(verified);
        resource.setActive(active);
        resource.setDemoData(demoData);
        return resource;
    }

    private static HealthCampEntity camp(
            String locality,
            String title,
            CampType campType,
            LocalDate campDate,
            CampStatus status,
            boolean demoData
    ) {
        HealthCampEntity camp = new HealthCampEntity();
        camp.setLocality(locality);
        camp.setTitle(title);
        camp.setCampType(campType);
        camp.setCampDate(campDate);
        camp.setStatus(status);
        camp.setActive(true);
        camp.setDemoData(demoData);
        return camp;
    }

    private record CampPlanningServiceFixture(
            CampPlanningService service,
            NeedAnalyticsService needAnalyticsService
    ) {}
}
