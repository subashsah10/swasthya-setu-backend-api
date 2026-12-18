package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.CampImpactStatus;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.ImpactService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ImpactControllerTest {

    private AuthService authService;
    private ImpactService impactService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        impactService = mock(ImpactService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ImpactController(authService, impactService))
                .build();
    }

    @Test
    void impactRequiresAnAuthenticatedAllowedRole() throws Exception {
        mockMvc.perform(get("/api/v2/camps/4/impact"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        when(authService.validateTokenAndGetClaims("Bearer invalid")).thenReturn(null);
        mockMvc.perform(get("/api/v2/camps/4/impact")
                        .header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());

        when(authService.validateTokenAndGetClaims("Bearer other"))
                .thenReturn(new AuthService.TokenClaims("other@example.org", "OTHER"));
        when(authService.requireRole("Bearer other", Set.of("NGO", "ADMIN")))
                .thenReturn(false);
        mockMvc.perform(get("/api/v2/camps/4/impact")
                        .header("Authorization", "Bearer other"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void impactReturnsNotFoundAndSuccessfulNGoAndAdminResponses() throws Exception {
        when(authService.validateTokenAndGetClaims("Bearer ngo"))
                .thenReturn(new AuthService.TokenClaims("ngo@example.org", "NGO"));
        when(authService.requireRole("Bearer ngo", Set.of("NGO", "ADMIN")))
                .thenReturn(true);
        when(authService.validateTokenAndGetClaims("Bearer admin"))
                .thenReturn(new AuthService.TokenClaims("admin@example.org", "ADMIN"));
        when(authService.requireRole("Bearer admin", Set.of("NGO", "ADMIN")))
                .thenReturn(true);
        when(impactService.impactFor(404L))
                .thenThrow(new ImpactService.CampNotFoundException());
        when(impactService.impactFor(4L)).thenReturn(measuredImpact());

        mockMvc.perform(get("/api/v2/camps/404/impact")
                        .header("Authorization", "Bearer ngo"))
                .andExpect(status().isNotFound());

        for (String token : List.of("Bearer ngo", "Bearer admin")) {
            mockMvc.perform(get("/api/v2/camps/4/impact")
                            .header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.impactStatus").value("MEASURED"))
                    .andExpect(jsonPath("$.delta").value(-0.2))
                    .andExpect(jsonPath("$.caution").value(ImpactService.CAUTION));
        }
    }

    @Test
    void publicFeedIsUnauthenticatedAndExposesOnlyStructuredFields() throws Exception {
        PublicImpactFeedItem realCamp = publicItem(1L);
        PublicImpactFeedItem demoCamp = publicItem(2L);
        when(impactService.publicImpactFeed(false)).thenReturn(List.of(realCamp));
        when(impactService.publicImpactFeed(true)).thenReturn(List.of(realCamp, demoCamp));

        mockMvc.perform(get("/api/v2/public/impact-feed")
                        .param("includeDemo", "false")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].campId").value(1))
                .andExpect(jsonPath("$[0].notes").doesNotExist())
                .andExpect(jsonPath("$[0].servicesDelivered").doesNotExist())
                .andExpect(jsonPath("$[0].description").doesNotExist())
                .andExpect(jsonPath("$[0].reportedBy").doesNotExist());

        mockMvc.perform(get("/api/v2/public/impact-feed")
                        .param("includeDemo", "true")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].campId").value(2));
        verify(impactService).publicImpactFeed(false);
        verify(impactService).publicImpactFeed(true);
    }

    private static CampImpactResponse measuredImpact() {
        return new CampImpactResponse(
                4L,
                "Sample",
                CampType.GENERAL_MOBILE,
                LocalDate.of(2026, 1, 1),
                CampStatus.COMPLETED,
                10,
                2,
                CampImpactStatus.MEASURED,
                LocalDate.of(2025, 12, 31),
                0.6,
                LocalDate.of(2026, 1, 29),
                0.4,
                -0.2,
                ImpactService.CAUTION
        );
    }

    private static PublicImpactFeedItem publicItem(Long campId) {
        return new PublicImpactFeedItem(
                campId,
                "Structured camp title",
                "Sample",
                CampType.GENERAL_MOBILE,
                LocalDate.of(2026, 1, 1),
                10,
                2,
                CampImpactStatus.MEASURED,
                LocalDate.of(2025, 12, 31),
                0.6,
                LocalDate.of(2026, 1, 29),
                0.4,
                -0.2,
                ImpactService.CAUTION
        );
    }
}
