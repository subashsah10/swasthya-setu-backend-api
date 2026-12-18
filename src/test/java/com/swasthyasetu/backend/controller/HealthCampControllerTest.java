package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HealthCampControllerTest {

    private HealthCampRepository campRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        campRepository = mock(HealthCampRepository.class);
        AuthService authService = mock(AuthService.class);
        AuditService auditService = mock(AuditService.class);
        when(authService.validateTokenAndGetClaims("Bearer admin-token"))
                .thenReturn(new AuthService.TokenClaims("admin@example.com", "ADMIN"));
        when(campRepository.save(any(HealthCampEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        mockMvc = MockMvcBuilders.standaloneSetup(new HealthCampController(
                campRepository, authService, auditService
        )).build();
    }

    @Test
    void createsCampWithOptionalCampTypeAndDefaultStatus() throws Exception {
        mockMvc.perform(post("/api/camps")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Mobile clinic","locality":"Avalahalli",
                                 "category":"GENERAL","campType":"GENERAL_MOBILE"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Mobile clinic"))
                .andExpect(jsonPath("$.locality").value("Avalahalli"))
                .andExpect(jsonPath("$.category").value("GENERAL"))
                .andExpect(jsonPath("$.campType").value("GENERAL_MOBILE"))
                .andExpect(jsonPath("$.status").value("PLANNED"));
    }

    @Test
    void createsCampWhenCampTypeIsOmitted() throws Exception {
        mockMvc.perform(post("/api/camps")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Screening camp","locality":"Avalahalli"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Screening camp"))
                .andExpect(jsonPath("$.campType").value(nullValue()))
                .andExpect(jsonPath("$.status").value("PLANNED"));

        var saved = forClass(HealthCampEntity.class);
        verify(campRepository).save(saved.capture());
        assertNull(saved.getValue().getCampType());
        assertEquals("Screening camp", saved.getValue().getTitle());
    }

    @Test
    void invalidCampTypeReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/camps")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Invalid camp","locality":"Avalahalli",
                                 "campType":"INVALID"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
