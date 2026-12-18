package com.swasthyasetu.backend.planning;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.SupportPreference;
import com.swasthyasetu.backend.scoring.CommunityContext;
import com.swasthyasetu.backend.scoring.LocalityNeed;
import com.swasthyasetu.backend.scoring.SupportRequestShare;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CampRecommendationEngineTest {

    private final CampRecommendationEngine engine = new CampRecommendationEngine(20.0);

    @Test
    void computesCompressedPopulationWeightsAndRanksByPriority() {
        LocalityPlanningInput alpha = input(
                "Alpha",
                LocalityNeed.Status.OK,
                0.5,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 0.5),
                25,
                null,
                10.0,
                Set.of()
        );
        LocalityPlanningInput beta = input(
                "Beta",
                LocalityNeed.Status.OK,
                0.4,
                LocalityNeed.Confidence.MEDIUM,
                Map.of(Barrier.COST, 0.8),
                100,
                null,
                null,
                Set.of()
        );

        List<CampRecommendation> recommendations =
                engine.recommend(List.of(alpha, beta), 2);

        assertEquals(List.of("Beta", "Alpha"),
                recommendations.stream().map(CampRecommendation::locality).toList());
        assertEquals(0.288, recommendations.get(0).priority(), 0.000001);
        assertEquals(0.2625, recommendations.get(1).priority(), 0.000001);
    }

    @Test
    void capsFitWhenSeveralMappedBarrierSharesSumAboveOne() {
        LocalityPlanningInput locality = input(
                "North",
                LocalityNeed.Status.OK,
                0.6,
                LocalityNeed.Confidence.HIGH,
                Map.of(
                        Barrier.DISTANCE_TRANSPORT, 0.7,
                        Barrier.NO_FACILITY, 0.6
                ),
                null,
                null,
                null,
                Set.of()
        );

        List<CampRecommendation> recommendations = engine.recommend(List.of(locality), 3);

        assertEquals(1, recommendations.size());
        assertEquals(CampType.GENERAL_MOBILE, recommendations.get(0).campType());
        assertEquals(0.6, recommendations.get(0).priority(), 0.000001);
    }

    @Test
    void mapsDistanceAndLegacyBarrierToMobileAndExcludesTransportOnlyNeed() {
        LocalityPlanningInput distance = input(
                "Distance",
                LocalityNeed.Status.OK,
                0.6,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.DISTANCE, 1.0),
                null,
                null,
                null,
                Set.of()
        );
        LocalityPlanningInput legacyDistance = input(
                "Legacy Distance",
                LocalityNeed.Status.OK,
                0.5,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.DISTANCE_TRANSPORT, 1.0),
                null,
                null,
                null,
                Set.of()
        );
        LocalityPlanningInput transportOnly = input(
                "Transport",
                LocalityNeed.Status.OK,
                0.9,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.TRANSPORT, 1.0),
                null,
                null,
                null,
                Set.of()
        );

        List<CampRecommendation> recommendations =
                engine.recommend(List.of(distance, legacyDistance, transportOnly), 3);

        assertEquals(List.of("Distance", "Legacy Distance"),
                recommendations.stream().map(CampRecommendation::locality).toList());
        assertTrue(recommendations.stream()
                .allMatch(recommendation ->
                        recommendation.campType() == CampType.GENERAL_MOBILE));
    }

    @Test
    void blendsBarrierAndTopSupportPreferenceSharesWithSixtyFortyWeights() {
        LocalityPlanningInput blended = input(
                "Blended",
                LocalityNeed.Status.OK,
                0.8,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.DISTANCE, 0.5),
                null,
                null,
                null,
                Set.of(),
                context(
                        LocalityNeed.Status.OK,
                        new SupportRequestShare(SupportPreference.MOBILE_MEDICAL_CAMPS, 0.25)
                )
        );
        LocalityPlanningInput barrierOnly = input(
                "Barrier only",
                LocalityNeed.Status.OK,
                0.7,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.DISTANCE, 0.5),
                null,
                null,
                null,
                Set.of()
        );

        List<CampRecommendation> recommendations =
                engine.recommend(List.of(blended, barrierOnly), 2);

        assertEquals(List.of("Barrier only", "Blended"),
                recommendations.stream().map(CampRecommendation::locality).toList());
        assertEquals(0.35, recommendations.get(0).priority(), 0.000001);
        assertEquals(0.32, recommendations.get(1).priority(), 0.000001);
    }

    @Test
    void mapsOnlySupportedQ7PreferencesToExistingCampTypes() {
        LocalityPlanningInput mobile = preferenceInput(
                "Mobile",
                SupportPreference.FREE_CHECKUP_CAMPS
        );
        LocalityPlanningInput awareness = preferenceInput(
                "Awareness",
                SupportPreference.AWARENESS_PROGRAMS
        );
        LocalityPlanningInput noCampType = preferenceInput(
                "Medicines",
                SupportPreference.AFFORDABLE_MEDICINES
        );

        List<CampRecommendation> recommendations =
                engine.recommend(List.of(mobile, awareness, noCampType), 3);

        assertEquals(Map.of(
                "Mobile", CampType.GENERAL_MOBILE,
                "Awareness", CampType.AWARENESS_OUTREACH
        ), recommendations.stream().collect(java.util.stream.Collectors.toMap(
                CampRecommendation::locality,
                CampRecommendation::campType
        )));
        assertTrue(recommendations.stream().noneMatch(
                recommendation -> recommendation.locality().equals("Medicines")));
    }

    @Test
    void fallsBackToBarrierFitWhenContextIsMissingInsufficientOrEmpty() {
        List<LocalityPlanningInput> localities = List.of(
                preferenceFallbackInput("No context", null),
                preferenceFallbackInput("Insufficient", context(
                        LocalityNeed.Status.INSUFFICIENT_DATA,
                        new SupportRequestShare(SupportPreference.MOBILE_MEDICAL_CAMPS, 0.8)
                )),
                preferenceFallbackInput("No answers", context(LocalityNeed.Status.OK))
        );

        List<CampRecommendation> recommendations = engine.recommend(localities, 3);

        assertEquals(3, recommendations.size());
        assertTrue(recommendations.stream()
                .allMatch(recommendation -> Math.abs(recommendation.priority() - 0.4) < 0.000001));
    }

    @Test
    void emitsNonCampNeedsWithoutCreatingARecommendationForThem() {
        LocalityPlanningInput transportDemand = input(
                "Transport need",
                LocalityNeed.Status.OK,
                0.9,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.TRANSPORT, 0.25),
                null,
                null,
                null,
                Set.of(),
                context(
                        LocalityNeed.Status.OK,
                        new SupportRequestShare(SupportPreference.BETTER_TRANSPORT, 0.20)
                )
        );

        assertTrue(engine.recommend(List.of(transportDemand), 1).isEmpty());
        assertEquals(2, engine.nonCampNeeds(List.of(transportDemand)).size());
        assertTrue(engine.nonCampNeeds(List.of(transportDemand)).stream()
                .allMatch(flag -> flag.contains("Transport need")));
    }

    @Test
    void selectsAtMostOneCampPerLocalityAndUsesDeterministicTypeTieBreak() {
        LocalityPlanningInput locality = input(
                "Avalahalli",
                LocalityNeed.Status.OK,
                0.5,
                LocalityNeed.Confidence.HIGH,
                Map.of(
                        Barrier.COST, 1.0,
                        Barrier.DISTANCE_TRANSPORT, 1.0,
                        Barrier.LANGUAGE, 1.0
                ),
                null,
                null,
                null,
                Set.of()
        );

        List<CampRecommendation> recommendations = engine.recommend(List.of(locality), 3);

        assertEquals(1, recommendations.size());
        assertEquals(CampType.AWARENESS_OUTREACH, recommendations.get(0).campType());
    }

    @Test
    void nullPopulationAndDistanceUseNeutralWeights() {
        LocalityPlanningInput locality = input(
                "No Census Data",
                LocalityNeed.Status.OK,
                0.7,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                null,
                Set.of()
        );

        CampRecommendation recommendation = engine.recommend(List.of(locality), 1).get(0);

        assertEquals(0.7, recommendation.priority(), 0.000001);
        assertTrue(recommendation.reasons().contains("Population is unknown."));
        assertTrue(recommendation.reasons().contains(
                "Distance to the nearest verified facility is unavailable."));
    }

    @Test
    void capsFacilityAccessWeightAtTwo() {
        LocalityPlanningInput locality = input(
                "Far Facility",
                LocalityNeed.Status.OK,
                0.5,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                50.0,
                Set.of()
        );

        CampRecommendation recommendation = engine.recommend(List.of(locality), 1).get(0);

        assertEquals(1.0, recommendation.priority(), 0.000001);
        assertTrue(recommendation.reasons().stream()
                .anyMatch(reason -> reason.contains("50.0 km")));
    }

    @Test
    void usesConfiguredFacilityDistanceLimit() {
        CampRecommendationEngine configuredEngine = new CampRecommendationEngine(10.0);
        LocalityPlanningInput locality = input(
                "Configured Facility",
                LocalityNeed.Status.OK,
                0.5,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                5.0,
                Set.of()
        );

        CampRecommendation recommendation =
                configuredEngine.recommend(List.of(locality), 1).get(0);

        assertEquals(0.75, recommendation.priority(), 0.000001);
    }

    @Test
    void appliesCooldownPenaltyAndExplainsRecentCamp() {
        LocalityPlanningInput locality = input(
                "Recent Camp",
                LocalityNeed.Status.OK,
                0.8,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                null,
                Set.of(CampType.FREE_SCREENING)
        );

        CampRecommendation recommendation = engine.recommend(List.of(locality), 1).get(0);

        assertEquals(0.24, recommendation.priority(), 0.000001);
        assertTrue(recommendation.reasons().stream()
                .anyMatch(reason -> reason.contains("recent")
                        && reason.contains("0.3 cooldown factor")));
    }

    @Test
    void excludesInsufficientDataAndPairsWithNoMappedFit() {
        LocalityPlanningInput insufficient = input(
                "Insufficient",
                LocalityNeed.Status.INSUFFICIENT_DATA,
                null,
                null,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                null,
                Set.of()
        );
        LocalityPlanningInput otherOnly = input(
                "Other",
                LocalityNeed.Status.OK,
                0.9,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.OTHER, 1.0),
                null,
                null,
                null,
                Set.of()
        );

        assertTrue(engine.recommend(List.of(insufficient, otherOnly), 3).isEmpty());
    }

    @Test
    void censusYearAndSingleBarrierAreIncludedInReasons() {
        LocalityPlanningInput locality = input(
                "Census",
                LocalityNeed.Status.OK,
                0.65,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                9000,
                2011,
                null,
                Set.of()
        );

        CampRecommendation recommendation = engine.recommend(List.of(locality), 1).get(0);

        assertTrue(recommendation.reasons().stream()
                .anyMatch(reason -> reason.contains("approximately, census 2011")));
        assertTrue(recommendation.reasons().stream()
                .anyMatch(reason -> reason.contains("Top barrier: cost (100.0%)")));
    }

    @Test
    void breaksEqualPriorityTiesByLocalityNameThenCampTypeName() {
        LocalityPlanningInput beta = input(
                "Beta",
                LocalityNeed.Status.OK,
                0.5,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                null,
                Set.of()
        );
        LocalityPlanningInput alpha = input(
                "Alpha",
                LocalityNeed.Status.OK,
                0.5,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                null,
                Set.of()
        );

        List<CampRecommendation> recommendations =
                engine.recommend(List.of(beta, alpha), 2);

        assertEquals(List.of("Alpha", "Beta"),
                recommendations.stream().map(CampRecommendation::locality).toList());
    }

    @Test
    void nonPositiveCapacityReturnsNoRecommendations() {
        LocalityPlanningInput locality = input(
                "Capacity",
                LocalityNeed.Status.OK,
                1.0,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 1.0),
                null,
                null,
                null,
                Set.of()
        );

        assertTrue(engine.recommend(List.of(locality), 0).isEmpty());
        assertTrue(engine.recommend(List.of(locality), -1).isEmpty());
    }

    private static LocalityPlanningInput input(
            String name,
            LocalityNeed.Status status,
            Double smoothedRate,
            LocalityNeed.Confidence confidence,
            Map<Barrier, Double> barrierShares,
            Integer population,
            Integer populationYear,
            Double nearestFacilityKm,
            Set<CampType> recentCampTypes
    ) {
        return input(
                name,
                status,
                smoothedRate,
                confidence,
                barrierShares,
                population,
                populationYear,
                nearestFacilityKm,
                recentCampTypes,
                null
        );
    }

    private static LocalityPlanningInput input(
            String name,
            LocalityNeed.Status status,
            Double smoothedRate,
            LocalityNeed.Confidence confidence,
            Map<Barrier, Double> barrierShares,
            Integer population,
            Integer populationYear,
            Double nearestFacilityKm,
            Set<CampType> recentCampTypes,
            CommunityContext context
    ) {
        return new LocalityPlanningInput(
                name,
                null,
                null,
                status,
                smoothedRate,
                confidence,
                barrierShares,
                population,
                populationYear,
                nearestFacilityKm,
                recentCampTypes,
                context
        );
    }

    private static LocalityPlanningInput preferenceInput(
            String locality,
            SupportPreference preference
    ) {
        return input(
                locality,
                LocalityNeed.Status.OK,
                0.8,
                LocalityNeed.Confidence.HIGH,
                Map.of(),
                null,
                null,
                null,
                Set.of(),
                context(
                        LocalityNeed.Status.OK,
                        new SupportRequestShare(preference, 0.5)
                )
        );
    }

    private static LocalityPlanningInput preferenceFallbackInput(
            String locality,
            CommunityContext context
    ) {
        return input(
                locality,
                LocalityNeed.Status.OK,
                0.8,
                LocalityNeed.Confidence.HIGH,
                Map.of(Barrier.COST, 0.5),
                null,
                null,
                null,
                Set.of(),
                context
        );
    }

    private static CommunityContext context(
            LocalityNeed.Status status,
            SupportRequestShare... supportRequests
    ) {
        return new CommunityContext(
                5,
                status,
                null,
                List.of(supportRequests),
                Map.of(),
                null,
                null
        );
    }
}
