package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.planning.CampPlanningProperties;
import com.swasthyasetu.backend.planning.CampPlanningResult;
import com.swasthyasetu.backend.planning.CampRecommendation;
import com.swasthyasetu.backend.planning.CampRecommendationEngine;
import com.swasthyasetu.backend.planning.LocalityPlanningInput;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.scoring.LocalityNeed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class CampPlanningService {

    private static final Logger logger = LoggerFactory.getLogger(CampPlanningService.class);
    private static final double EARTH_RADIUS_KM = 6371.0;

    private final NeedAnalyticsService needAnalyticsService;
    private final LocalityRepository localityRepository;
    private final HealthcareResourceRepository healthcareResourceRepository;
    private final HealthCampRepository healthCampRepository;
    private final CampPlanningProperties properties;
    private final boolean defaultIncludeDemo;
    private final CampRecommendationEngine recommendationEngine;

    public CampPlanningService(
            NeedAnalyticsService needAnalyticsService,
            LocalityRepository localityRepository,
            HealthcareResourceRepository healthcareResourceRepository,
            HealthCampRepository healthCampRepository,
            CampPlanningProperties properties,
            @Value("${app.analytics.include-demo-default:false}") boolean defaultIncludeDemo
    ) {
        this.needAnalyticsService = needAnalyticsService;
        this.localityRepository = localityRepository;
        this.healthcareResourceRepository = healthcareResourceRepository;
        this.healthCampRepository = healthCampRepository;
        this.properties = properties;
        this.defaultIncludeDemo = defaultIncludeDemo;
        this.recommendationEngine =
                new CampRecommendationEngine(properties.getMaxFacilityKm());
    }

    public CampPlanningResult recommend(int campsAvailable, Boolean requestedIncludeDemo) {
        boolean includeDemo = requestedIncludeDemo == null
                ? defaultIncludeDemo : requestedIncludeDemo;
        List<LocalityEntity> localities = localityRepository.findByActiveTrue();
        Map<String, NeedAnalyticsService.LocalityNeedView> scoringByLocality =
                scoringByLocality(needAnalyticsService.localities(includeDemo, null, null));
        List<HealthcareResourceEntity> resources =
                verifiedResources(includeDemo);
        List<HealthCampEntity> camps = healthCampRepository.findAll();
        LocalDate cooldownStart = LocalDate.now(ZoneOffset.UTC)
                .minusDays(properties.getCooldownDays());

        List<LocalityPlanningInput> inputs = new ArrayList<>();
        for (LocalityEntity locality : localities) {
            NeedAnalyticsService.LocalityNeedView scoring = scoringByLocality.get(
                    localityKey(locality.getName()));
            if (scoring == null) {
                scoring = needAnalyticsService.locality(locality.getName(), includeDemo);
            }
            LocalityNeed need = scoring.need();
            inputs.add(new LocalityPlanningInput(
                    locality.getName(),
                    locality.getLatitude(),
                    locality.getLongitude(),
                    need.status(),
                    need.smoothedRate(),
                    need.confidence(),
                    need.barrierShares(),
                    locality.getPopulation(),
                    locality.getPopulationYear(),
                    nearestFacilityDistance(locality, resources),
                    recentCampTypes(locality, camps, cooldownStart, includeDemo),
                    scoring.context()
            ));
        }

        List<CampRecommendation> recommendations =
                recommendationEngine.recommend(inputs, campsAvailable);
        long blendedFitCount = inputs.stream()
                .filter(recommendationEngine::usesBlendedFit)
                .count();
        long barrierOnlyFitCount = inputs.size() - blendedFitCount;
        long unknownPopulationCount = localities.stream()
                .filter(locality -> locality.getPopulation() == null)
                .count();
        List<String> assumptions = new ArrayList<>();
        assumptions.add(
                "Facility distance is straight-line Haversine distance, not routed travel time.");
        assumptions.add(String.format(
                Locale.ROOT,
                "Population is unknown for %d of %d localities (treated as weight 1.0).",
                unknownPopulationCount,
                localities.size()
        ));
        assumptions.add(String.format(
                Locale.ROOT,
                "Camp fit used 0.6 barrier / 0.4 Q7 preference blending for %d localities "
                        + "and barrier-only fit for %d localities.",
                blendedFitCount,
                barrierOnlyFitCount
        ));
        assumptions.add("Q7 preference fit uses the available top three support requests only.");
        if (localities.stream().anyMatch(locality -> locality.getPopulationYear() != null)) {
            assumptions.add("Population figures with a population year are approximate census estimates.");
        }

        logger.info(
                "Created {} camp recommendations for {} active localities (includeDemo={})",
                recommendations.size(),
                localities.size(),
                includeDemo
        );
        return new CampPlanningResult(
                recommendations,
                assumptions,
                recommendationEngine.nonCampNeeds(inputs)
        );
    }

    private List<HealthcareResourceEntity> verifiedResources(boolean includeDemo) {
        return healthcareResourceRepository.findAll().stream()
                .filter(HealthcareResourceEntity::isVerified)
                .filter(HealthcareResourceEntity::isActive)
                .filter(resource -> includeDemo || !resource.isDemoData())
                .filter(resource -> resource.getLatitude() != null
                        && resource.getLongitude() != null)
                .toList();
    }

    private Set<CampType> recentCampTypes(
            LocalityEntity locality,
            List<HealthCampEntity> camps,
            LocalDate cooldownStart,
            boolean includeDemo
    ) {
        Set<CampType> recentTypes = new HashSet<>();
        for (HealthCampEntity camp : camps) {
            if (!camp.isActive()
                    || camp.getStatus() == CampStatus.CANCELLED
                    || camp.getCampType() == null
                    || camp.getCampDate() == null
                    || camp.getCampDate().isBefore(cooldownStart)
                    || (!includeDemo && camp.isDemoData())
                    || camp.getLocality() == null
                    || !camp.getLocality().equalsIgnoreCase(locality.getName())) {
                continue;
            }
            recentTypes.add(camp.getCampType());
        }
        return Set.copyOf(recentTypes);
    }

    private static Map<String, NeedAnalyticsService.LocalityNeedView> scoringByLocality(
            List<NeedAnalyticsService.LocalityNeedView> views
    ) {
        Map<String, NeedAnalyticsService.LocalityNeedView> byName = new HashMap<>();
        for (NeedAnalyticsService.LocalityNeedView view : views) {
            if (view.name() != null) {
                byName.putIfAbsent(localityKey(view.name()), view);
            }
        }
        return byName;
    }

    private static Double nearestFacilityDistance(
            LocalityEntity locality,
            List<HealthcareResourceEntity> resources
    ) {
        if (locality.getLatitude() == null || locality.getLongitude() == null) {
            return null;
        }
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (HealthcareResourceEntity resource : resources) {
            double distance = haversineKm(
                    locality.getLatitude(),
                    locality.getLongitude(),
                    resource.getLatitude(),
                    resource.getLongitude()
            );
            nearestDistance = Math.min(nearestDistance, distance);
        }
        return Double.isFinite(nearestDistance) ? nearestDistance : null;
    }

    private static double haversineKm(
            double latitude1,
            double longitude1,
            double latitude2,
            double longitude2
    ) {
        double latitudeDelta = Math.toRadians(latitude2 - latitude1);
        double longitudeDelta = Math.toRadians(longitude2 - longitude1);
        double haversine = Math.pow(Math.sin(latitudeDelta / 2.0), 2)
                + Math.cos(Math.toRadians(latitude1))
                * Math.cos(Math.toRadians(latitude2))
                * Math.pow(Math.sin(longitudeDelta / 2.0), 2);
        double centralAngle = 2.0 * Math.asin(Math.sqrt(Math.clamp(haversine, 0.0, 1.0)));
        return EARTH_RADIUS_KM * centralAngle;
    }

    private static String localityKey(String localityName) {
        return localityName.toLowerCase(Locale.ROOT);
    }
}
