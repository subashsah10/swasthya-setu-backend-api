package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.PostgresTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DemoDataPostgresTest extends PostgresTestBase {

    @Autowired
    private DemoDataService demoDataService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
                "delete from survey_barriers where survey_id in "
                        + "(select id from surveys where demo_data = true)"
        );
        jdbcTemplate.update("delete from surveys where demo_data = true");
        jdbcTemplate.update("delete from healthcare_resources where demo_data = true");
    }

    @Test
    void resetCanBeCalledTwiceAgainstPostgres() {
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
    }
}
