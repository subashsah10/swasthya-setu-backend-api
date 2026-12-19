package com.swasthyasetu.backend;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class NeedTrendsPostgresTest extends PostgresTestBase {

    private static final String PREFIX = "B1 Trends PG ";
    private static final Set<String> LOCALITIES = Set.of(
            PREFIX + "Avalahalli",
            PREFIX + "Kengeri",
            PREFIX + "Whitefield"
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void seedThreeLocalities() {
        cleanFixture();
        for (String locality : LOCALITIES) {
            jdbcTemplate.update(
                    "insert into localities (name, demo_data, active) values (?, false, true)",
                    locality
            );
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int responseCount = 10;
        for (String locality : LOCALITIES) {
            insertSnapshot(locality, today, 0.4, responseCount++, false);
        }
    }

    @AfterEach
    void removeThreeLocalities() {
        cleanFixture();
    }

    @Test
    void trendsEndpointReturnsAllThreePostgresLocalitiesAndAscendingSeries()
            throws Exception {
        var result = mockMvc.perform(get("/api/v2/analytics/trends")
                        .param("weeks", "12")
                        .param("includeDemo", "false"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        assertEquals(12, response.get("weeks").intValue());
        Instant.parse(response.get("generatedAt").textValue());

        Map<String, JsonNode> entries = StreamSupport.stream(
                        response.get("localities").spliterator(), false)
                .filter(item -> LOCALITIES.contains(item.get("locality").textValue()))
                .collect(Collectors.toMap(
                        item -> item.get("locality").textValue(),
                        item -> item
                ));
        assertEquals(3, entries.size());
        for (String locality : LOCALITIES) {
            JsonNode series = entries.get(locality).get("series");
            assertEquals(1, series.size());
            assertEquals(0.4, series.get(0).get("smoothedRate").doubleValue());
            assertTrue(series.get(0).has("ciLow"));
            assertTrue(series.get(0).has("ciHigh"));
            assertTrue(series.get(0).has("responseCount"));
        }
    }

    private void insertSnapshot(
            String locality,
            LocalDate date,
            double rate,
            int responseCount,
            boolean demoData
    ) {
        jdbcTemplate.update(
                "insert into need_snapshots (locality, snapshot_date, smoothed_rate, raw_rate, "
                        + "effective_n, response_count, ci_low, ci_high, demo_data) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                locality,
                date,
                rate,
                rate,
                (double) responseCount,
                responseCount,
                rate - 0.1,
                rate + 0.1,
                demoData
        );
    }

    private void cleanFixture() {
        jdbcTemplate.update("delete from need_snapshots where locality like ?", PREFIX + "%");
        jdbcTemplate.update("delete from localities where name like ?", PREFIX + "%");
    }
}
