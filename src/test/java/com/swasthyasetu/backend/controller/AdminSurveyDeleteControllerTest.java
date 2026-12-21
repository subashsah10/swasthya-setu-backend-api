package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.AuditLogRepository;
import com.swasthyasetu.backend.repository.ChgsConfigRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.NgoUserRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.DemoDataService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminSurveyDeleteControllerTest {

    private static final String ADMIN_AUTH = "Bearer admin-token";
    private static final String NGO_AUTH = "Bearer ngo-token";

    private SurveyRepository surveyRepository;
    private AuthService authService;
    private AuditService auditService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        surveyRepository = mock(SurveyRepository.class);
        NgoUserRepository ngoUserRepository = mock(NgoUserRepository.class);
        ChgsConfigRepository chgsConfigRepository = mock(ChgsConfigRepository.class);
        LocalityRepository localityRepository = mock(LocalityRepository.class);
        AuditLogRepository auditLogRepository = mock(AuditLogRepository.class);
        auditService = mock(AuditService.class);
        DemoDataService demoDataService = mock(DemoDataService.class);

        when(authService.validateTokenAndGetClaims(ADMIN_AUTH))
                .thenReturn(new AuthService.TokenClaims("admin@example.org", "ADMIN"));
        when(authService.validateTokenAndGetClaims(NGO_AUTH))
                .thenReturn(new AuthService.TokenClaims("ngo@example.org", "NGO"));

        AdminController controller = new AdminController(
                authService,
                surveyRepository,
                ngoUserRepository,
                chgsConfigRepository,
                localityRepository,
                auditLogRepository,
                auditService,
                demoDataService
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void adminCanDeleteSurveyAndReceivesNoContent() throws Exception {
        SurveyEntity survey = new SurveyEntity();
        survey.setId(17L);
        when(surveyRepository.findById(17L)).thenReturn(Optional.of(survey));

        mockMvc.perform(delete("/api/admin/surveys/17").header("Authorization", ADMIN_AUTH))
                .andExpect(status().isNoContent());

        verify(surveyRepository).delete(survey);
        verify(auditService).record(any(), eq("DELETE"), eq("Survey"), eq(17L), any());
    }

    @Test
    void missingSurveyReturnsNotFound() throws Exception {
        when(surveyRepository.findById(404L)).thenReturn(Optional.empty());

        mockMvc.perform(delete("/api/admin/surveys/404").header("Authorization", ADMIN_AUTH))
                .andExpect(status().isNotFound());

        verify(surveyRepository, never()).delete(any(SurveyEntity.class));
    }

    @Test
    void deleteRequiresAdminRole() throws Exception {
        mockMvc.perform(delete("/api/admin/surveys/17").header("Authorization", NGO_AUTH))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/surveys/17"))
                .andExpect(status().isUnauthorized());

        verify(surveyRepository, never()).findById(any());
    }
}
