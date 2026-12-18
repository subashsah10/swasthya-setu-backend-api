package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:survey-v2-1-controller;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.auth.token-secret=local-test-secret-with-at-least-32-bytes"
})
@AutoConfigureMockMvc
class SurveyV2_1ControllerIntegrationTest {

    private static final String LOCALITY = "Survey v2.1 controller test";
    private static final AtomicInteger REMOTE_IP = new AtomicInteger(1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private LocalityRepository localityRepository;

    @Autowired
    private SurveyRepository surveyRepository;

    @BeforeEach
    void resetFixture() {
        jdbcTemplate.update(
                "delete from survey_barriers where survey_id in "
                        + "(select id from surveys where locality = ?)",
                LOCALITY
        );
        jdbcTemplate.update(
                "delete from survey_nearby_facilities where survey_id in "
                        + "(select id from surveys where locality = ?)",
                LOCALITY
        );
        jdbcTemplate.update("delete from surveys where locality = ?", LOCALITY);
        localityRepository.findByNameIgnoreCase(LOCALITY).ifPresent(localityRepository::delete);

        LocalityEntity locality = new LocalityEntity();
        locality.setName(LOCALITY);
        locality.setActive(true);
        locality.setDemoData(false);
        localityRepository.save(locality);
    }

    @Test
    void exclusiveNearbyFacilityAnswersCannotBeCombined() throws Exception {
        mockMvc.perform(submit(standardBody(UUID.randomUUID().toString(),
                        "\"nearbyFacilities\":[\"NONE_NEARBY\",\"PHC\"]")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(submit(standardBody(UUID.randomUUID().toString(),
                        "\"nearbyFacilities\":[\"NOT_SURE\",\"NONE_NEARBY\"]")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validMultiSelectAndNeededCareFalsePersistAllNewFields() throws Exception {
        String clientSubmissionId = UUID.randomUUID().toString();
        mockMvc.perform(submit(standardBody(clientSubmissionId, """
                        "travelTimeBand":"FROM_31_TO_60",
                        "nearbyFacilities":["PHC","CHC"],
                        "supportPreference":"MORE_NEARBY_CENTRES",
                        "knowsFreeServices":"NOT_SURE"
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissionRef").isNotEmpty());

        var saved = surveyRepository.findByClientSubmissionId(clientSubmissionId)
                .orElseThrow();
        assertEquals(Boolean.FALSE, saved.getNeededCare());
        assertEquals("FROM_31_TO_60", jdbcTemplate.queryForObject(
                "select travel_time_band from surveys where client_submission_id = ?",
                String.class,
                clientSubmissionId
        ));
        assertEquals("MORE_NEARBY_CENTRES", jdbcTemplate.queryForObject(
                "select support_preference from surveys where client_submission_id = ?",
                String.class,
                clientSubmissionId
        ));
        assertEquals("NOT_SURE", jdbcTemplate.queryForObject(
                "select knows_free_services from surveys where client_submission_id = ?",
                String.class,
                clientSubmissionId
        ));
        Long surveyId = jdbcTemplate.queryForObject(
                "select id from surveys where client_submission_id = ?",
                Long.class,
                clientSubmissionId
        );
        List<String> facilities = jdbcTemplate.queryForList(
                "select facility_type from survey_nearby_facilities where survey_id = ? "
                        + "order by facility_type",
                String.class,
                surveyId
        );
        assertEquals(List.of("CHC", "PHC"), facilities);
    }

    @Test
    void oldPayloadWithoutNewQuestionsStillReturnsOk() throws Exception {
        String clientSubmissionId = UUID.randomUUID().toString();
        String body = """
                {
                  "clientSubmissionId":"%s",
                  "locality":"%s",
                  "neededCare":false
                }
                """.formatted(clientSubmissionId, LOCALITY);

        mockMvc.perform(submit(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissionRef").isNotEmpty());
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from surveys where client_submission_id = ? "
                        + "and travel_time_band is null and support_preference is null "
                        + "and knows_free_services is null",
                Integer.class,
                clientSubmissionId
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from survey_nearby_facilities where survey_id = "
                        + "(select id from surveys where client_submission_id = ?)",
                Integer.class,
                clientSubmissionId
        ));
    }

    private MockHttpServletRequestBuilder submit(String body) {
        String remoteAddress = "192.0.2." + REMOTE_IP.getAndIncrement();
        return post("/api/v2/surveys")
                .with(request -> {
                    request.setRemoteAddr(remoteAddress);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static String standardBody(String clientSubmissionId, String extraFields) {
        return """
                {
                  "clientSubmissionId":"%s",
                  "locality":"%s",
                  "neededCare":false,
                  %s,
                  "feedback":""
                }
                """.formatted(clientSubmissionId, LOCALITY, extraFields);
    }
}
