package com.swasthyasetu.backend;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlywayPostgresTest extends PostgresTestBase {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayAppliesMigrationsAndHibernateValidatePasses() {
        assertEquals(7, flyway.info().applied().length);
        assertEquals(0, flyway.info().pending().length);
        flyway.validate();
        assertTrue(jdbcTemplate.queryForObject(
                "select count(*) from information_schema.tables "
                + "where table_name in "
                + "('surveys','survey_barriers','need_snapshots','camp_outcomes',"
                + "'survey_nearby_facilities')",
                Integer.class
        ) >= 5);
        assertEquals(4, jdbcTemplate.queryForObject(
                "select count(*) from information_schema.columns "
                        + "where table_schema = 'public' and "
                        + "((table_name = 'localities' and column_name in "
                        + "('population', 'population_year')) or "
                        + "(table_name = 'health_camps' and column_name in "
                        + "('camp_type', 'status')))",
                Integer.class
        ));
        assertEquals(3, jdbcTemplate.queryForObject(
                "select count(*) from information_schema.columns "
                        + "where table_schema = 'public' and table_name = 'surveys' "
                        + "and column_name in ('travel_time_band', 'support_preference', "
                        + "'knows_free_services')",
                Integer.class
        ));
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from information_schema.columns "
                        + "where table_schema = 'public' and table_name = 'localities' "
                        + "and column_name = 'catchment_radius_km' "
                        + "and data_type = 'double precision' and is_nullable = 'YES'",
                Integer.class
        ));
    }
}
