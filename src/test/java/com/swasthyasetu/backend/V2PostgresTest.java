package com.swasthyasetu.backend;

import com.swasthyasetu.backend.repository.SurveyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class V2PostgresTest extends PostgresTestBase {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private SurveyRepository surveyRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void resetDatabase() {
        jdbcTemplate.update(
                "delete from survey_barriers where survey_id in "
                        + "(select id from surveys where locality = 'Avalahalli')");
        jdbcTemplate.update("delete from surveys where locality = 'Avalahalli'");
        jdbcTemplate.update("delete from need_snapshots where locality = 'Avalahalli'");
        jdbcTemplate.update("delete from localities where name = 'Avalahalli'");
        jdbcTemplate.update(
                "insert into localities (name, demo_data, active) "
                        + "values ('Avalahalli', false, true)"
        );
    }

    @Test
    void postsSurveysAndReadsAnalyticsAndTrend() throws Exception {
        String[] outcomes = {
                "NOT_RECEIVED", "DELAYED", "ON_TIME",
                "NOT_RECEIVED", "DELAYED", "ON_TIME"
        };
        for (int i = 0; i < outcomes.length; i++) {
            mockMvc.perform(post("/api/v2/surveys")
                            .contentType("application/json")
                            .content(surveyBody(
                                    "00000000-0000-4000-8000-" + String.format("%012d", i),
                                    outcomes[i])))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v2/analytics/localities"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v2/analytics/localities/Avalahalli/trend"))
                .andExpect(status().isOk());
    }

    @Test
    void duplicateClientSubmissionReturnsOneSubmissionReference() throws Exception {
        String body = surveyBody("10000000-0000-4000-8000-000000000001", "NOT_RECEIVED");
        MvcResult first = mockMvc.perform(post("/api/v2/surveys")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult second = mockMvc.perform(post("/api/v2/surveys")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode firstJson = objectMapper.readTree(first.getResponse().getContentAsByteArray());
        JsonNode secondJson = objectMapper.readTree(second.getResponse().getContentAsByteArray());
        assertEquals(firstJson.get("submissionRef").textValue(),
                secondJson.get("submissionRef").textValue());
        assertEquals(1,
                surveyRepository.findByClientSubmissionId(
                        "10000000-0000-4000-8000-000000000001").stream().count());
    }

    private static String surveyBody(String clientSubmissionId, String outcome) {
        String barriers = "ON_TIME".equals(outcome)
                ? "\"barriers\":[],"
                : "\"barriers\":[\"COST\"],";
        return """
                {
                  "clientSubmissionId":"%s",
                  "locality":"Avalahalli",
                  "neededCare":true,
                  "careOutcome":"%s",
                  %s
                  "travelMinutes":30
                }
                """.formatted(clientSubmissionId, outcome, barriers);
    }
}
