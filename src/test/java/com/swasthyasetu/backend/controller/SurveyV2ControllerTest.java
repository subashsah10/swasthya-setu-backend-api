package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.SubmissionGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SurveyV2ControllerTest {

    private SurveyRepository surveyRepository;
    private LocalityRepository localityRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        surveyRepository = mock(SurveyRepository.class);
        localityRepository = mock(LocalityRepository.class);
        LocalityEntity locality = new LocalityEntity();
        locality.setName("Avalahalli");
        when(localityRepository.findByNameIgnoreCaseAndActiveTrue("Avalahalli"))
                .thenReturn(Optional.of(locality));
        when(surveyRepository.save(any(SurveyEntity.class))).thenAnswer(invocation -> {
            SurveyEntity survey = invocation.getArgument(0);
            survey.setSubmissionRef("SS-V2");
            return survey;
        });
        when(surveyRepository.findByClientSubmissionId(any())).thenReturn(Optional.empty());

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SurveyV2Controller(
                        surveyRepository, localityRepository, new SubmissionGuard()))
                .setValidator(validator)
                .build();
    }

    @Test
    void honeypotReturnsOkWithoutSaving() throws Exception {
        mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody(false).replace("}", ",\"website\":\"bot\"}")))
                .andExpect(status().isOk());
        verifyNoInteractions(surveyRepository);
    }

    @Test
    void rateLimitReturnsTooManyRequests() throws Exception {
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/v2/surveys")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(validBody(false)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody(false)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void unknownLocalityReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody(false).replace("Avalahalli", "Unknown")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void neededCareRequiresOutcomeAndBarrierWhenUnmet() throws Exception {
        mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody(true).replace(",\"careOutcome\":\"NOT_RECEIVED\"", "")
                                .replace(",\"barriers\":[\"COST\"]", "")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody(true).replace(",\"barriers\":[\"COST\"]", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void existingClientSubmissionIsIdempotent() throws Exception {
        SurveyEntity existing = new SurveyEntity();
        existing.setSubmissionRef("SS-EXISTING");
        when(surveyRepository.findByClientSubmissionId(any()))
                .thenReturn(Optional.of(existing));

        mockMvc.perform(post("/api/v2/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody(false)))
                .andExpect(status().isOk());
    }

    private static String validBody(boolean neededCare) {
        String id = UUID.randomUUID().toString();
        if (neededCare) {
            return """
                    {"clientSubmissionId":"%s","locality":"Avalahalli","neededCare":true,
                     "careOutcome":"NOT_RECEIVED","barriers":["COST"]}
                    """.formatted(id).replace("\n", "").trim();
        }
        return """
                {"clientSubmissionId":"%s","locality":"Avalahalli","neededCare":false}
                """.formatted(id).replace("\n", "").trim();
    }
}
