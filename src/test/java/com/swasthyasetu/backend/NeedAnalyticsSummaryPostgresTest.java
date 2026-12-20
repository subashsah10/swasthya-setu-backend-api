package com.swasthyasetu.backend;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class NeedAnalyticsSummaryPostgresTest extends PostgresTestBase {

    private static final String LOCALITY = "Summary PostgreSQL Fixture";
    private static final String REF_PREFIX = "90000000-0000-4000-8000-00000000000";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void summaryEndpointReportsMeasuredFieldsAfterMinimumResponses() throws Exception {
        jdbcTemplate.update(
                "insert into localities (name, demo_data, active) values (?, false, true) "
                        + "on conflict (name) do nothing",
                LOCALITY
        );
        for (int i = 0; i < 5; i++) {
            String body = """
                    {"clientSubmissionId":"%s","locality":"%s",
                     "neededCare":true,"careOutcome":"NOT_RECEIVED",
                     "barriers":["COST"],"travelMinutes":30}
                    """.formatted(REF_PREFIX + i, LOCALITY);
            mockMvc.perform(post("/api/v2/surveys")
                            .contentType("application/json")
                            .content(body))
                    .andExpect(status().isOk());
        }

        var response = mockMvc.perform(get("/api/v2/analytics/summary"))
                .andExpect(status().isOk())
                .andReturn();
        var summary = new ObjectMapper().readTree(response.getResponse().getContentAsByteArray());
        assertEquals("OK", summary.get("cityWideStatus").textValue());
        assertTrue(summary.get("cityWideRate").isNumber());
        assertTrue(summary.get("topBarrier").isTextual());
        assertTrue(summary.get("responseCount").intValue() >= 5);
    }

    @AfterEach
    void cleanFixture() {
        jdbcTemplate.update(
                "delete from survey_barriers where survey_id in "
                        + "(select id from surveys where client_submission_id like ?)",
                REF_PREFIX + "%"
        );
        jdbcTemplate.update(
                "delete from surveys where client_submission_id like ?",
                REF_PREFIX + "%"
        );
        jdbcTemplate.update("delete from need_snapshots where locality = ?", LOCALITY);
        jdbcTemplate.update("delete from localities where name = ?", LOCALITY);
    }
}
