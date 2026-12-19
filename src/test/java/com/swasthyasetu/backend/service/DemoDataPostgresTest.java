package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.PostgresTestBase;
import com.swasthyasetu.backend.CampImpactStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class DemoDataPostgresTest extends PostgresTestBase {

    @Autowired
    private DemoDataService demoDataService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ImpactService impactService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void clearExistingDemoRows() {
        deleteDemoRows();
    }

    @AfterEach
    void removeDemoRows() {
        deleteDemoRows();
    }

    private void deleteDemoRows() {
        jdbcTemplate.update(
                "delete from camp_outcomes where camp_id in "
                        + "(select id from health_camps where demo_data = true)"
        );
        jdbcTemplate.update("delete from health_camps where demo_data = true");
        jdbcTemplate.update("delete from need_snapshots where demo_data = true");
        jdbcTemplate.update(
                "delete from survey_barriers where survey_id in "
                        + "(select id from surveys where demo_data = true)"
        );
        jdbcTemplate.update("delete from surveys where demo_data = true");
        jdbcTemplate.update("delete from healthcare_resources where demo_data = true");
    }

    @Test
    void resetCanBeCalledTwiceAgainstPostgres() throws Exception {
        assertEquals(4, demoDataService.resetDemoSurveys());
        Integer fixtureResources = jdbcTemplate.queryForObject(
                "select count(*) from healthcare_resources "
                        + "where name like '[Demo] Verified Resource Fixture %'",
                Integer.class
        );
        assertEquals(4, demoDataService.resetDemoSurveys());
        assertEquals(fixtureResources, jdbcTemplate.queryForObject(
                "select count(*) from healthcare_resources "
                        + "where name like '[Demo] Verified Resource Fixture %'",
                Integer.class
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from surveys where demo_data = true and schema_version = 2 "
                        + "and (travel_time_band is null or support_preference is null "
                        + "or knows_free_services is null)",
                Integer.class
        ));
        assertTrue(jdbcTemplate.queryForObject(
                "select count(*) from survey_nearby_facilities nf "
                        + "join surveys s on s.id = nf.survey_id "
                        + "where s.demo_data = true and s.schema_version = 2",
                Integer.class
        ) > 0);

        assertEquals(5, jdbcTemplate.queryForObject(
                "select count(*) from health_camps where demo_data = true",
                Integer.class
        ));
        assertEquals(3, jdbcTemplate.queryForObject(
                "select count(*) from camp_outcomes o join health_camps c "
                        + "on c.id = o.camp_id where c.demo_data = true "
                        + "and c.status = 'COMPLETED'",
                Integer.class
        ));
        assertEquals(18, jdbcTemplate.queryForObject(
                "select count(*) from need_snapshots where demo_data = true "
                        + "and locality in ('Avalahalli', 'Whitefield', 'Kengeri')",
                Integer.class
        ));

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        assertEquals(1, campCount("Avalahalli", today.minusDays(70), "COMPLETED"));
        assertEquals(1, campCount("Whitefield", today.minusDays(50), "COMPLETED"));
        assertEquals(1, campCount("Kengeri", today.minusDays(35), "COMPLETED"));
        assertEquals(1, campCount("Yelahanka", today.plusDays(10), "PLANNED"));
        assertEquals(1, campCount("Devanahalli", today.plusDays(24), "PLANNED"));

        var impactFeed = impactService.publicImpactFeed(true);
        assertEquals(3, impactFeed.size());
        assertTrue(impactFeed.stream()
                .filter(item -> item.impactStatus() == CampImpactStatus.MEASURED)
                .count() >= 2);
        mockMvc.perform(get("/api/v2/public/impact-feed")
                        .param("includeDemo", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].impactStatus", hasItem("MEASURED")));
    }

    private int campCount(String locality, LocalDate date, String status) {
        return jdbcTemplate.queryForObject(
                "select count(*) from health_camps where demo_data = true "
                        + "and locality = ? and camp_date = ? and status = ?",
                Integer.class,
                locality,
                date,
                status
        );
    }
}
