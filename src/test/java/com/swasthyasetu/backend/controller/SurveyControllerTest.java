package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.SubmissionGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SurveyControllerTest {

    private SurveyRepository surveyRepository;
    private AuthService authService;
    private AuditService auditService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        surveyRepository = mock(SurveyRepository.class);
        authService = mock(AuthService.class);
        auditService = mock(AuditService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SurveyController(
                        surveyRepository,
                        authService,
                        auditService,
                        new SubmissionGuard()
                ))
                .setValidator(validator)
                .build();
        when(surveyRepository.save(any(SurveyEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void serverControlledFieldsOverrideSubmittedValues() throws Exception {
        mockMvc.perform(post("/api/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "locality": "Server fields locality",
                                  "problem": "Problem",
                                  "severity": "Low",
                                  "id": 99,
                                  "reviewStatus": "FLAGGED",
                                  "demoData": true
                                }
                                """))
                .andExpect(status().isOk());

        ArgumentCaptor<SurveyEntity> captor = ArgumentCaptor.forClass(SurveyEntity.class);
        verify(surveyRepository).save(captor.capture());
        SurveyEntity saved = captor.getValue();
        assertNull(saved.getId());
        assertEquals("APPROVED", saved.getReviewStatus());
        assertFalse(saved.getDemoData());
    }

    @Test
    void invalidSeverityReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "locality": "Invalid severity locality",
                                  "problem": "Problem",
                                  "severity": "Critical"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void feedbackOverOneThousandCharactersReturnsBadRequest() throws Exception {
        String feedback = "x".repeat(1001);
        mockMvc.perform(post("/api/surveys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "locality": "Long feedback locality",
                                  "problem": "Problem",
                                  "feedback": "%s"
                                }
                                """.formatted(feedback)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void surveyAdminEndpointsRejectMissingAndGarbageTokens() throws Exception {
        mockMvc.perform(get("/api/surveys"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/surveys")
                        .header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/surveys/1/flag"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/surveys/1/flag")
                        .header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void surveyAdminEndpointsAllowNgoToken() throws Exception {
        String authorization = "Bearer valid-ngo";
        when(authService.requireRole(
                eq(authorization),
                eq(java.util.Set.of("NGO", "ADMIN"))
        )).thenReturn(true);
        when(authService.validateTokenAndGetClaims(authorization))
                .thenReturn(new AuthService.TokenClaims("ngo@example.com", "NGO"));

        mockMvc.perform(get("/api/surveys")
                        .header("Authorization", authorization))
                .andExpect(status().isOk());

        SurveyEntity survey = new SurveyEntity();
        survey.setId(1L);
        when(surveyRepository.findById(1L)).thenReturn(java.util.Optional.of(survey));

        mockMvc.perform(post("/api/surveys/1/flag")
                        .header("Authorization", authorization))
                .andExpect(status().isOk());
    }
}
