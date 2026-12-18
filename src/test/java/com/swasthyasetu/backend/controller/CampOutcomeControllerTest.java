package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.CampOutcomeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CampOutcomeControllerTest {

    private static final String AUTHORIZATION = "Bearer valid";
    private static final AuthService.TokenClaims NGO =
            new AuthService.TokenClaims("reporter@example.org", "NGO");

    private AuthService authService;
    private CampOutcomeService campOutcomeService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        campOutcomeService = mock(CampOutcomeService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new CampOutcomeController(authService, campOutcomeService))
                .setValidator(validator)
                .build();
        when(authService.validateTokenAndGetClaims(AUTHORIZATION)).thenReturn(NGO);
        when(authService.requireRole(AUTHORIZATION, Set.of("NGO", "ADMIN")))
                .thenReturn(true);
    }

    @Test
    void postAndGetWithoutTokenReturnUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v2/camps/4/outcome")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendees\":3}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
        mockMvc.perform(get("/api/v2/camps/4/outcome"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void invalidTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v2/camps/4/outcome")
                        .header("Authorization", "Bearer invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendees\":3}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenWithoutAllowedRoleReturnsForbidden() throws Exception {
        when(authService.validateTokenAndGetClaims("Bearer other"))
                .thenReturn(new AuthService.TokenClaims("other@example.org", "OTHER"));
        when(authService.requireRole("Bearer other", Set.of("NGO", "ADMIN")))
                .thenReturn(false);

        mockMvc.perform(get("/api/v2/camps/4/outcome")
                        .header("Authorization", "Bearer other"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void negativeCountsAndOversizedNotesReturnBadRequest() throws Exception {
        String oversizedNotes = "x".repeat(1001);
        for (String body : new String[]{
                "{\"attendees\":-1}",
                "{\"attendees\":0,\"referrals\":-1}",
                "{\"attendees\":0,\"notes\":\"" + oversizedNotes + "\"}"
        }) {
            mockMvc.perform(post("/api/v2/camps/4/outcome")
                            .header("Authorization", AUTHORIZATION)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void missingCampAndMissingOutcomeReturnNotFound() throws Exception {
        when(campOutcomeService.reportOutcome(
                eq(404L), any(CampOutcomeRequest.class), eq(NGO)))
                .thenThrow(new CampOutcomeService.CampNotFoundException());
        when(campOutcomeService.outcomeForCamp(404L)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/v2/camps/404/outcome")
                        .header("Authorization", AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendees\":0}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v2/camps/404/outcome")
                        .header("Authorization", AUTHORIZATION))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateOutcomeReturnsConflict() throws Exception {
        when(campOutcomeService.reportOutcome(
                eq(4L), any(CampOutcomeRequest.class), eq(NGO)))
                .thenThrow(new CampOutcomeService.CampOutcomeAlreadyExistsException());

        mockMvc.perform(post("/api/v2/camps/4/outcome")
                        .header("Authorization", AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendees\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error")
                        .value("An outcome already exists for this camp"));
    }

    @Test
    void concurrentDuplicateConstraintViolationReturnsConflict() throws Exception {
        when(campOutcomeService.reportOutcome(
                eq(4L), any(CampOutcomeRequest.class), eq(NGO)))
                .thenThrow(new DataIntegrityViolationException("duplicate camp_id"));
        when(campOutcomeService.hasOutcomeForCamp(4L)).thenReturn(true);

        mockMvc.perform(post("/api/v2/camps/4/outcome")
                        .header("Authorization", AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendees\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void successReturnsDtoWithTokenActor() throws Exception {
        when(campOutcomeService.reportOutcome(
                eq(4L), any(CampOutcomeRequest.class), eq(NGO)))
                .thenReturn(new CampOutcomeResponse(
                        8L, 4L, 3, 0, "Screening", "Completed",
                        NGO.email(), Instant.parse("2026-12-18T00:00:00Z")
                ));

        mockMvc.perform(post("/api/v2/camps/4/outcome")
                        .header("Authorization", AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendees\":3,\"reportedBy\":\"spoof@example.org\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportedBy").value(NGO.email()))
                .andExpect(jsonPath("$.referrals").value(0));
    }
}
