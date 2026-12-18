package com.swasthyasetu.backend;

import com.swasthyasetu.backend.repository.CampOutcomeRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.service.ImpactService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class CampImpactPostgresTest extends PostgresTestBase {

    private static final String LOCALITY = "Impact PostgreSQL locality";
    private static final String REAL_TITLE = "Impact PostgreSQL real camp";
    private static final String DEMO_TITLE = "Impact PostgreSQL demo camp";

    @Autowired
    private ImpactService impactService;

    @Autowired
    private HealthCampRepository healthCampRepository;

    @Autowired
    private CampOutcomeRepository campOutcomeRepository;

    @Autowired
    private NeedSnapshotRepository needSnapshotRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void clearFixtures() {
        deleteFixtures();
    }

    @AfterEach
    void removeFixtures() {
        deleteFixtures();
    }

    @Test
    void impactUsesCompletedCampOutcomeAndStrictlyMatchesSnapshotDemoFlag() throws Exception {
        LocalDate campDate = LocalDate.now(ZoneOffset.UTC).minusDays(60);
        HealthCampEntity realCamp = healthCampRepository.save(newCamp(REAL_TITLE, campDate, false));
        HealthCampEntity demoCamp = healthCampRepository.save(newCamp(DEMO_TITLE, campDate, true));

        CampOutcomeEntity outcome = new CampOutcomeEntity();
        outcome.setCampId(realCamp.getId());
        outcome.setAttendees(24);
        outcome.setReferrals(3);
        outcome.setReportedBy("private-reporter@example.org");
        outcome.setNotes("private outcome notes");
        outcome.setServicesDelivered("private service description");
        campOutcomeRepository.saveAndFlush(outcome);

        needSnapshotRepository.save(snapshot(campDate.minusDays(1), 0.70, false));
        needSnapshotRepository.save(snapshot(campDate.plusDays(28), 0.45, false));
        needSnapshotRepository.save(snapshot(campDate.minusDays(1), 0.30, true));
        needSnapshotRepository.saveAndFlush(snapshot(campDate.plusDays(28), 0.10, true));

        var realImpact = impactService.impactFor(realCamp.getId());
        var demoImpact = impactService.impactFor(demoCamp.getId());

        assertEquals(CampImpactStatus.MEASURED, realImpact.impactStatus());
        assertEquals(24, realImpact.attendees());
        assertEquals(3, realImpact.referrals());
        assertEquals(-0.25, realImpact.delta(), 0.000001);
        assertEquals(CampImpactStatus.MEASURED, demoImpact.impactStatus());
        assertEquals(0.30, demoImpact.beforeRate());
        assertEquals(0.10, demoImpact.afterRate());
        assertEquals(-0.20, demoImpact.delta(), 0.000001);

        mockMvc.perform(get("/api/v2/public/impact-feed")
                        .param("includeDemo", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].campId").value(realCamp.getId()))
                .andExpect(jsonPath("$[0].notes").doesNotExist())
                .andExpect(jsonPath("$[0].servicesDelivered").doesNotExist())
                .andExpect(jsonPath("$[0].description").doesNotExist())
                .andExpect(jsonPath("$[0].reportedBy").doesNotExist());

        mockMvc.perform(get("/api/v2/public/impact-feed")
                        .param("includeDemo", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].campId")
                        .value(containsInAnyOrder(realCamp.getId().intValue(),
                                demoCamp.getId().intValue())));
    }

    private static HealthCampEntity newCamp(String title, LocalDate campDate, boolean demo) {
        HealthCampEntity camp = new HealthCampEntity();
        camp.setTitle(title);
        camp.setLocality(LOCALITY);
        camp.setCampType(CampType.GENERAL_MOBILE);
        camp.setCampDate(campDate);
        camp.setStatus(CampStatus.COMPLETED);
        camp.setActive(true);
        camp.setDemoData(demo);
        return camp;
    }

    private static NeedSnapshotEntity snapshot(
            LocalDate snapshotDate,
            double rate,
            boolean demo
    ) {
        NeedSnapshotEntity snapshot = new NeedSnapshotEntity();
        snapshot.setLocality(LOCALITY);
        snapshot.setSnapshotDate(snapshotDate);
        snapshot.setSmoothedRate(rate);
        snapshot.setRawRate(rate);
        snapshot.setEffectiveN(5.0);
        snapshot.setResponseCount(5);
        snapshot.setDemoData(demo);
        return snapshot;
    }

    private void deleteFixtures() {
        jdbcTemplate.update(
                "delete from camp_outcomes where camp_id in "
                        + "(select id from health_camps where title in (?, ?))",
                REAL_TITLE,
                DEMO_TITLE
        );
        jdbcTemplate.update(
                "delete from health_camps where title in (?, ?)",
                REAL_TITLE,
                DEMO_TITLE
        );
        jdbcTemplate.update(
                "delete from need_snapshots where locality = ?",
                LOCALITY
        );
    }
}
