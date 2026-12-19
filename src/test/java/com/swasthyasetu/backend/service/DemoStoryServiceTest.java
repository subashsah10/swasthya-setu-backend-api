package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.CampImpactStatus;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.repository.CampOutcomeRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-story-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class DemoStoryServiceTest {

    @Autowired
    private DemoDataService demoDataService;

    @Autowired
    private HealthCampRepository campRepository;

    @Autowired
    private CampOutcomeRepository campOutcomeRepository;

    @Autowired
    private ImpactService impactService;

    @Test
    void resetCreatesAnIdempotentMeasuredDemoStory() {
        assertEquals(4, demoDataService.resetDemoSurveys());
        assertEquals(4, demoDataService.resetDemoSurveys());

        var demoCamps = campRepository.findAll().stream()
                .filter(camp -> camp.isDemoData())
                .toList();
        assertEquals(5, demoCamps.size());
        assertEquals(3, demoCamps.stream()
                .filter(camp -> camp.getStatus() == CampStatus.COMPLETED).count());
        assertEquals(3, campOutcomeRepository.count());

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        assertTrue(demoCamps.stream().anyMatch(camp ->
                "Avalahalli".equals(camp.getLocality())
                        && camp.getCampDate().equals(today.minusDays(70))));
        assertTrue(demoCamps.stream().anyMatch(camp ->
                "Whitefield".equals(camp.getLocality())
                        && camp.getCampDate().equals(today.minusDays(50))));
        assertTrue(demoCamps.stream().anyMatch(camp ->
                "Kengeri".equals(camp.getLocality())
                        && camp.getCampDate().equals(today.minusDays(35))));

        var feed = impactService.publicImpactFeed(true);
        assertEquals(3, feed.size());
        assertTrue(feed.stream()
                .filter(item -> item.impactStatus() == CampImpactStatus.MEASURED)
                .count() >= 2);
        assertTrue(feed.stream()
                .filter(item -> item.impactStatus() == CampImpactStatus.MEASURED)
                .filter(item -> item.delta() != null && item.delta() < 0.0)
                .count() >= 2);
    }
}
