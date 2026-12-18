package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.PostgresTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class NeedSnapshotPostgresTest extends PostgresTestBase {

    private static final String EXISTING_LOCALITY = "Snapshot Existing PG Locality";
    private static final String LATE_LOCALITY = "Snapshot Late PG Locality";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NeedSnapshotService snapshotService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void resetFixtureLocalities() {
        removeFixtureLocalities();
        insertLocality(EXISTING_LOCALITY);
    }

    @AfterEach
    void cleanFixtureLocalities() {
        removeFixtureLocalities();
    }

    private void removeFixtureLocalities() {
        jdbcTemplate.update(
                "delete from need_snapshots where locality in (?, ?)",
                EXISTING_LOCALITY,
                LATE_LOCALITY
        );
        jdbcTemplate.update(
                "delete from localities where name in (?, ?)",
                EXISTING_LOCALITY,
                LATE_LOCALITY
        );
    }

    @Test
    void analyticsCreatesSnapshotForLocalityAddedAfterTodaysSnapshots() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        snapshotService.takeSnapshot(today);
        List<Long> existingSnapshotIds = snapshotIds(EXISTING_LOCALITY, today);
        assertEquals(2, existingSnapshotIds.size());

        insertLocality(LATE_LOCALITY);

        mockMvc.perform(get("/api/v2/analytics/localities"))
                .andExpect(status().isOk());

        assertEquals(2, snapshotIds(LATE_LOCALITY, today).size());
        assertEquals(existingSnapshotIds, snapshotIds(EXISTING_LOCALITY, today));
    }

    private void insertLocality(String name) {
        jdbcTemplate.update(
                "insert into localities (name, demo_data, active) values (?, false, true)",
                name
        );
    }

    private List<Long> snapshotIds(String locality, LocalDate today) {
        return jdbcTemplate.queryForList(
                "select id from need_snapshots where locality = ? "
                        + "and snapshot_date = ? order by demo_data",
                Long.class,
                locality,
                today
        );
    }
}
