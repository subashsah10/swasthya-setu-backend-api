package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.PostgresTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class SurveyFlowPostgresTest extends PostgresTestBase {

    private static final String LOCALITY = "Postgres Test Locality";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetDatabase() {
        jdbcTemplate.update(
                "delete from survey_barriers where survey_id in "
                        + "(select id from surveys where locality = ?)",
                LOCALITY
        );
        jdbcTemplate.update("delete from surveys where locality = ?", LOCALITY);
        jdbcTemplate.update("delete from need_snapshots where locality = ?", LOCALITY);
        jdbcTemplate.update("delete from localities where name = ?", LOCALITY);
        jdbcTemplate.update(
                "insert into localities (name, demo_data, active) values (?, false, true)",
                LOCALITY
        );
    }

    @Test
    void submissionsFlowIntoLocalityAnalyticsAndTrend() throws Exception {
        for (int i = 0; i < 6; i++) {
            mockMvc.perform(post("/api/v2/surveys")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(submission(UUID.randomUUID().toString())))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v2/analytics/localities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value(LOCALITY))
                .andExpect(jsonPath("$[0].need.status").value("OK"))
                .andExpect(jsonPath("$[0].need.count").value(6))
                .andExpect(jsonPath("$[0].need.band").value("CRITICAL"));

        mockMvc.perform(get("/api/v2/analytics/localities/{name}/trend", LOCALITY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series[0].responseCount").value(6));
    }

    @Test
    void duplicateClientSubmissionReturnsOriginalReferenceAndStoresOneRow()
            throws Exception {
        String clientSubmissionId = UUID.randomUUID().toString();
        MvcResult firstResponse = mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submission(clientSubmissionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissionRef").isNotEmpty())
                .andReturn();

        MvcResult secondResponse = mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submission(clientSubmissionId)))
                .andExpect(status().isOk())
                .andReturn();

        assertEquals(firstResponse.getResponse().getContentAsString(),
                secondResponse.getResponse().getContentAsString());
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from surveys where client_submission_id = ?",
                Integer.class,
                clientSubmissionId
        ));
    }

    private static String submission(String clientSubmissionId) {
        return """
                {"clientSubmissionId":"%s","locality":"%s","neededCare":true,
                 "careOutcome":"NOT_RECEIVED","barriers":["COST"]}
                """.formatted(clientSubmissionId, LOCALITY).replace("\n", "").trim();
    }
}
