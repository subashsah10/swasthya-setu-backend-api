package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.CampType;
import com.swasthyasetu.backend.planning.CampPlanningResult;
import com.swasthyasetu.backend.planning.CampRecommendation;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.CampPlanningService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CampPlanningControllerTest {

    private AuthService authService;
    private CampPlanningService campPlanningService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        campPlanningService = mock(CampPlanningService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new CampPlanningController(authService, campPlanningService))
                .setValidator(validator)
                .build();
    }

    @Test
    void missingTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v2/camps/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campsAvailable\":2}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void invalidTokenReturnsUnauthorized() throws Exception {
        when(authService.isValidBearerToken("Bearer invalid"))
                .thenReturn(false);

        mockMvc.perform(post("/api/v2/camps/recommendations")
                        .header("Authorization", "Bearer invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campsAvailable\":2}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void authenticatedUserWithoutAllowedRoleReturnsForbidden() throws Exception {
        when(authService.isValidBearerToken("Bearer unauthorized"))
                .thenReturn(true);
        when(authService.requireRole(
                "Bearer unauthorized", Set.of("NGO", "ADMIN")))
                .thenReturn(false);

        mockMvc.perform(post("/api/v2/camps/recommendations")
                        .header("Authorization", "Bearer unauthorized")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campsAvailable\":2}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void invalidCampsAvailableReturnsBadRequest() throws Exception {
        for (String request : List.of(
                "{\"campsAvailable\":0}",
                "{\"campsAvailable\":11}",
                "{\"campsAvailable\":null}"
        )) {
            mockMvc.perform(post("/api/v2/camps/recommendations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void ngoAndAdminCanReceiveRecommendationsAndAssumptions() throws Exception {
        CampPlanningResult result = new CampPlanningResult(
                List.of(new CampRecommendation(
                        "Avalahalli",
                        CampType.GENERAL_MOBILE,
                        0.75,
                        List.of("High unmet need and distance barrier.")
                )),
                List.of(
                        "Facility distance is straight-line Haversine distance, not routed travel time.",
                        "Population is unknown for 1 of 1 localities (treated as weight 1.0)."
                ),
                List.of("Avalahalli has significant demand for better transportation (a non-camp need).")
        );
        when(authService.isValidBearerToken("Bearer ngo")).thenReturn(true);
        when(authService.requireRole("Bearer ngo", Set.of("NGO", "ADMIN")))
                .thenReturn(true);
        when(authService.isValidBearerToken("Bearer admin")).thenReturn(true);
        when(authService.requireRole("Bearer admin", Set.of("NGO", "ADMIN")))
                .thenReturn(true);
        when(campPlanningService.recommend(2, false)).thenReturn(result);
        when(campPlanningService.recommend(2, null)).thenReturn(result);

        mockMvc.perform(post("/api/v2/camps/recommendations")
                        .header("Authorization", "Bearer ngo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campsAvailable\":2,\"includeDemo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[0].locality")
                        .value("Avalahalli"))
                .andExpect(jsonPath("$.recommendations[0].campType")
                        .value("GENERAL_MOBILE"))
                .andExpect(jsonPath("$.recommendations[0].priority").value(0.75))
                .andExpect(jsonPath("$.nonCampNeeds[0]")
                        .value("Avalahalli has significant demand for better transportation (a non-camp need)."))
                .andExpect(jsonPath("$.assumptions[0]")
                        .value("Facility distance is straight-line Haversine distance, not routed travel time."));

        mockMvc.perform(post("/api/v2/camps/recommendations")
                        .header("Authorization", "Bearer admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campsAvailable\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[0].locality")
                        .value("Avalahalli"))
                .andExpect(jsonPath("$.assumptions[1]")
                        .value("Population is unknown for 1 of 1 localities (treated as weight 1.0)."));
    }
}
