package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

        List<LocalityEntity> localities = ensureDemoLocalities();
        ensureVerifiedDemoResources(localities.get(0));
        List<SurveyEntity> demoSurveys = new ArrayList<>();
        demoSurveys.add(demoSurvey(
                localities.get(0).getName(), "Low", "LOW",
                "Affordable Pharmacy", "Low reported gap fixture"
        ));
        demoSurveys.add(demoSurvey(
                localities.get(1).getName(), "Low", "LOW",
                "Mobile Health Camp", "Moderate reported gap fixture"
        ));
        demoSurveys.add(demoSurvey(
                localities.get(2).getName(), "Medium", "MODERATE",
                "Nearby Hospital / Clinic", "High reported gap fixture"
        ));
        demoSurveys.add(demoSurvey(
                localities.get(3).getName(), "High", "HIGH",
                "Women / Elderly / Disability Support",
                "Very high reported gap fixture"
        ));
        surveyRepository.saveAll(demoSurveys);
        return demoSurveys.size();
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
}
