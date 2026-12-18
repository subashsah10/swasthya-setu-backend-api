package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;
import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.KnowsFreeServices;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.NearbyFacility;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.SupportPreference;
import com.swasthyasetu.backend.TravelTimeBand;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

@Service
public class DemoDataService {

    private final SurveyRepository surveyRepository;
    private final LocalityRepository localityRepository;
    private final HealthcareResourceRepository resourceRepository;

    public DemoDataService(
            SurveyRepository surveyRepository,
            LocalityRepository localityRepository,
            HealthcareResourceRepository resourceRepository
    ) {
        this.surveyRepository = surveyRepository;
        this.localityRepository = localityRepository;
        this.resourceRepository = resourceRepository;
    }

    @Transactional
    public int resetDemoSurveys() {
        List<SurveyEntity> existingDemoSurveys = surveyRepository.findAll().stream()
                .filter(survey -> Boolean.TRUE.equals(survey.getDemoData()))
                .toList();
        surveyRepository.deleteAll(existingDemoSurveys);
        surveyRepository.flush();

        List<LocalityEntity> localities = ensureDemoLocalities();
        ensureVerifiedDemoResources(localities.get(0));
        List<SurveyEntity> legacyDemoSurveys = new ArrayList<>();
        legacyDemoSurveys.add(demoSurvey(
                localities.get(0).getName(), "Low", "LOW",
                "Affordable Pharmacy", "Low reported gap fixture"
        ));
        legacyDemoSurveys.add(demoSurvey(
                localities.get(1).getName(), "Low", "LOW",
                "Mobile Health Camp", "Moderate reported gap fixture"
        ));
        legacyDemoSurveys.add(demoSurvey(
                localities.get(2).getName(), "Medium", "MODERATE",
                "Nearby Hospital / Clinic", "High reported gap fixture"
        ));
        legacyDemoSurveys.add(demoSurvey(
                localities.get(3).getName(), "High", "HIGH",
                "Women / Elderly / Disability Support",
                "Very high reported gap fixture"
        ));
        List<SurveyEntity> v2DemoSurveys = createV2DemoSurveys(localities);
        List<SurveyEntity> allDemoSurveys = new ArrayList<>(legacyDemoSurveys);
        allDemoSurveys.addAll(v2DemoSurveys);
        surveyRepository.saveAll(allDemoSurveys);
        return legacyDemoSurveys.size();
    }

    private List<LocalityEntity> ensureDemoLocalities() {
        List<Map.Entry<String, double[]>> defaultLocalities = List.of(
                Map.entry("Avalahalli", new double[]{13.123, 77.579}),
                Map.entry("Yelahanka", new double[]{13.100, 77.596}),
                Map.entry("Harohalli", new double[]{12.750, 77.510}),
                Map.entry("Whitefield", new double[]{12.969, 77.750}),
                Map.entry("Kengeri", new double[]{12.917, 77.483}),
                Map.entry("Devanahalli", new double[]{13.247, 77.713})
        );
        List<LocalityEntity> localities = new ArrayList<>();
        for (Map.Entry<String, double[]> entry : defaultLocalities) {
            LocalityEntity locality = localityRepository
                    .findByNameIgnoreCase(entry.getKey())
                    .orElseGet(() -> {
                        LocalityEntity created = new LocalityEntity();
                        created.setName(entry.getKey());
                        created.setLatitude(entry.getValue()[0]);
                        created.setLongitude(entry.getValue()[1]);
                        created.setActive(true);
                        created.setDemoData(true);
                        return localityRepository.save(created);
                    });
            localities.add(locality);
        }
        return localities;
    }

    private void ensureVerifiedDemoResources(LocalityEntity locality) {
        long verifiedCount = resourceRepository.findAll().stream()
                .filter(HealthcareResourceEntity::isActive)
                .filter(HealthcareResourceEntity::isVerified)
                .filter(resource -> resource.getLocality() != null
                        && resource.getLocality().equalsIgnoreCase(locality.getName()))
                .count();

        int fixtureNumber = 1;
        while (verifiedCount < 3) {
            String name = "[Demo] Verified Resource Fixture " + fixtureNumber++;
            if (resourceRepository.findAll().stream()
                    .anyMatch(resource -> name.equals(resource.getName()))) {
                continue;
            }
            HealthcareResourceEntity resource = new HealthcareResourceEntity();
            resource.setName(name);
            resource.setCategory("PHC");
            resource.setLocality(locality.getName());
            resource.setAddress("[Demo] Approximate locality-level location");
            resource.setLatitude(locality.getLatitude());
            resource.setLongitude(locality.getLongitude());
            resource.setContactInfo("Demo record - verify locally");
            resource.setOperatingHours("Demo schedule - verify locally");
            resource.setVerified(true);
            resource.setActive(true);
            resource.setDemoData(true);
            resourceRepository.save(resource);
            verifiedCount++;
        }
    }

    private SurveyEntity demoSurvey(
            String locality,
            String severity,
            String rating,
            String support,
            String fixture
    ) {
        SurveyEntity survey = new SurveyEntity();
        survey.setLocality(locality);
        survey.setProblem("[Demo] " + fixture);
        survey.setSeverity(severity);
        survey.setSupportNeeded(support);
        survey.setFeedback("");
        survey.setStatus("OPEN");
        survey.setReviewStatus("APPROVED");
        survey.setDemoData(true);
        survey.setAccessibilityRating(rating);
        survey.setAffordabilityRating(rating);
        survey.setTransportationRating(rating);
        survey.setAwarenessRating(rating);
        survey.setCreatedAt(Instant.now());
        return survey;
    }

    private List<SurveyEntity> createV2DemoSurveys(List<LocalityEntity> localities) {
        Random random = new Random(42);
        List<Barrier> allBarriers = List.of(Barrier.values());
        Map<String, Profile> profiles = Map.of(
                "Avalahalli", new Profile(
                        0.15, List.of(Barrier.COST), TravelTimeBand.FROM_15_TO_30, false),
                "Yelahanka", new Profile(
                        0.25, List.of(Barrier.DISTANCE, Barrier.TRANSPORT),
                        TravelTimeBand.UNDER_15, false),
                "Harohalli", new Profile(
                        0.60,
                        List.of(Barrier.NO_FACILITY, Barrier.DISTANCE, Barrier.TRANSPORT),
                        TravelTimeBand.OVER_60,
                        true),
                "Whitefield", new Profile(
                        0.30,
                        List.of(Barrier.LONG_WAIT, Barrier.COST),
                        TravelTimeBand.UNDER_15,
                        false),
                "Kengeri", new Profile(
                        0.45,
                        List.of(Barrier.COST, Barrier.LANGUAGE),
                        TravelTimeBand.FROM_15_TO_30,
                        false),
                "Devanahalli", new Profile(
                        0.55,
                        List.of(
                                Barrier.DISTANCE,
                                Barrier.TRANSPORT,
                                Barrier.DONT_KNOW_WHERE
                        ),
                        TravelTimeBand.FROM_31_TO_60,
                        true)
        );

        List<SurveyEntity> surveys = new ArrayList<>();
        for (int localityIndex = 0; localityIndex < localities.size(); localityIndex++) {
            LocalityEntity locality = localities.get(localityIndex);
            Profile profile = profiles.get(locality.getName());
            for (int i = 0; i < 40; i++) {
                SurveyEntity survey = new SurveyEntity();
                survey.setLocality(locality.getName());
                survey.setSchemaVersion(2);
                survey.setNeededCare(random.nextDouble() < 0.85);
                survey.setDemoData(true);
                survey.setReviewStatus("APPROVED");
                survey.setCreatedAt(Instant.now().minusSeconds(
                        random.nextInt(120 * 24 * 60 * 60)));
                survey.setClientSubmissionId(
                        "demo-v2-" + localityIndex + "-" + i);

                if (Boolean.TRUE.equals(survey.getNeededCare())) {
                    if (random.nextDouble() < profile.unmetProbability()) {
                        survey.setCareOutcome(
                                random.nextDouble() < 0.60
                                        ? CareOutcome.NOT_RECEIVED : CareOutcome.DELAYED);
                        Barrier primaryBarrier = random.nextDouble() < 0.70
                                ? profile.barriers().get(
                                        random.nextInt(profile.barriers().size()))
                                : allBarriers.get(random.nextInt(allBarriers.size()));
                        Set<Barrier> barriers = new HashSet<>();
                        barriers.add(primaryBarrier);
                        if (random.nextDouble() < 0.25) {
                            List<Barrier> secondBarrierOptions = allBarriers.stream()
                                    .filter(barrier -> barrier != primaryBarrier)
                                    .toList();
                            barriers.add(secondBarrierOptions.get(
                                    random.nextInt(secondBarrierOptions.size())));
                        }
                        survey.setBarriers(Set.copyOf(barriers));
                        survey.setProblem("Household healthcare need");
                    } else {
                        survey.setCareOutcome(CareOutcome.ON_TIME);
                        survey.setBarriers(Set.of());
                        survey.setProblem("Household healthcare need");
                    }
                } else {
                    survey.setCareOutcome(null);
                    survey.setBarriers(Set.of());
                    survey.setProblem("No household healthcare need");
                }

                survey.setTravelTimeBand(profile.travelTimeBand());
                survey.setNearbyFacilities(sampleNearbyFacilities(profile, random));
                survey.setSupportPreference(sampleSupportPreference(profile, random));
                survey.setKnowsFreeServices(sampleFreeServicesKnowledge(profile, random));
                int highNeedBonus = profile.unmetProbability() >= 0.45 ? 35 : 0;
                survey.setTravelMinutes(10 + random.nextInt(111)
                        + highNeedBonus);
                if (survey.getTravelMinutes() > 120) {
                    survey.setTravelMinutes(120);
                }
                survey.setSubmissionRef(
                        "DEMO-V2-" + localityIndex + "-" + i);
                surveys.add(survey);
            }
        }
        return surveys;
    }

    private static Set<NearbyFacility> sampleNearbyFacilities(
            Profile profile,
            Random random
    ) {
        if (random.nextDouble() < (profile.remote() ? 0.22 : 0.04)) {
            return Set.of(NearbyFacility.NONE_NEARBY);
        }
        if (random.nextDouble() < (profile.remote() ? 0.16 : 0.04)) {
            return Set.of(NearbyFacility.NOT_SURE);
        }

        List<NearbyFacility> available = new ArrayList<>(List.of(
                NearbyFacility.GOVERNMENT_HOSPITAL,
                NearbyFacility.PHC,
                NearbyFacility.CHC,
                NearbyFacility.PRIVATE_HOSPITAL_CLINIC
        ));
        Collections.shuffle(available, random);
        int maxFacilities = profile.remote() ? 2 : available.size();
        int selectedCount = 1 + random.nextInt(maxFacilities);
        return Set.copyOf(available.subList(0, selectedCount));
    }

    private static SupportPreference sampleSupportPreference(
            Profile profile,
            Random random
    ) {
        Barrier dominantBarrier =
                profile.barriers().get(random.nextInt(profile.barriers().size()));
        return switch (dominantBarrier) {
            case COST -> random.nextBoolean()
                    ? SupportPreference.FREE_CHECKUP_CAMPS
                    : SupportPreference.AFFORDABLE_MEDICINES;
            case DISTANCE, DISTANCE_TRANSPORT -> SupportPreference.MOBILE_MEDICAL_CAMPS;
            case TRANSPORT -> SupportPreference.BETTER_TRANSPORT;
            case DONT_KNOW_WHERE, LANGUAGE, FEAR_STIGMA ->
                    SupportPreference.AWARENESS_PROGRAMS;
            case NO_FACILITY, LONG_WAIT -> SupportPreference.MORE_NEARBY_CENTRES;
            case OTHER -> SupportPreference.OTHER;
        };
    }

    private static KnowsFreeServices sampleFreeServicesKnowledge(
            Profile profile,
            Random random
    ) {
        double awarenessGapProbability = 0.15 + profile.unmetProbability() * 0.70;
        if (random.nextDouble() >= awarenessGapProbability) {
            return KnowsFreeServices.YES;
        }
        return random.nextDouble() < 0.65
                ? KnowsFreeServices.NO
                : KnowsFreeServices.NOT_SURE;
    }

    private record Profile(
            double unmetProbability,
            List<Barrier> barriers,
            TravelTimeBand travelTimeBand,
            boolean remote
    ) {}
}
