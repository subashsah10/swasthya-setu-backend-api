package com.swasthyasetu.backend;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FlywayPostgresTest extends PostgresTestBase {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayAppliesMigrationsAndHibernateValidatePasses() {
        assertTrue(flyway.info().all().length >= 3);
        assertTrue(jdbcTemplate.queryForObject(
                "select count(*) from information_schema.tables "
                        + "where table_name in ('surveys','survey_barriers','need_snapshots')",
                Integer.class
        ) >= 3);
    }
}
