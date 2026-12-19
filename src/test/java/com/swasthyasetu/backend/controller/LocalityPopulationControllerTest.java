package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LocalityPopulationControllerTest {

    private AuthService authService;
    private LocalityRepository localityRepository;
    private AuditService auditService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        localityRepository = mock(LocalityRepository.class);
        auditService = mock(AuditService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new LocalityPopulationController(
                        authService, localityRepository, auditService))
                .setValidator(validator)
                .build();
    }

    @Test
    void missingTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(patch("/api/v2/admin/localities/7/population")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"population":12000,"populationYear":2025}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void ngoTokenReturnsForbidden() throws Exception {
        when(authService.isValidBearerToken("Bearer ngo-token")).thenReturn(true);
        when(authService.requireRole("Bearer ngo-token", Set.of("ADMIN")))
                .thenReturn(false);

        mockMvc.perform(patch("/api/v2/admin/localities/7/population")
                        .header("Authorization", "Bearer ngo-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"population":12000,"populationYear":2025}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void adminCanSetPopulationAndYear() throws Exception {
        authorizeAdmin();
        LocalityEntity locality = locality(7L, "Avalahalli");
        when(localityRepository.findById(7L)).thenReturn(Optional.of(locality));
        when(localityRepository.save(any(LocalityEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(patch("/api/v2/admin/localities/7/population")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"population":12000,"populationYear":2025}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.name").value("Avalahalli"))
                .andExpect(jsonPath("$.population").value(12000))
                .andExpect(jsonPath("$.populationYear").value(2025));

        verify(authService).requireRole("Bearer admin-token", Set.of("ADMIN"));
        assertEquals(12000, locality.getPopulation());
        assertEquals(2025, locality.getPopulationYear());
    }

    @Test
    void adminCanClearPopulationAndYear() throws Exception {
        authorizeAdmin();
        LocalityEntity locality = locality(7L, "Avalahalli");
        locality.setPopulation(12000);
        locality.setPopulationYear(2025);
        when(localityRepository.findById(7L)).thenReturn(Optional.of(locality));
        when(localityRepository.save(any(LocalityEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(patch("/api/v2/admin/localities/7/population")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"population":null,"populationYear":null}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.population").value(nullValue()))
                .andExpect(jsonPath("$.populationYear").value(nullValue()));

        assertNull(locality.getPopulation());
        assertNull(locality.getPopulationYear());
    }

    @Test
    void nonPositivePopulationReturnsBadRequest() throws Exception {
        mockMvc.perform(patch("/api/v2/admin/localities/7/population")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"population":0,"populationYear":2025}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void outOfRangePopulationYearReturnsBadRequest() throws Exception {
        mockMvc.perform(patch("/api/v2/admin/localities/7/population")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"population":12000,"populationYear":2101}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingLocalityReturnsNotFound() throws Exception {
        authorizeAdmin();
        when(localityRepository.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(patch("/api/v2/admin/localities/99/population")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"population":12000,"populationYear":2025}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void catchmentRequiresAdminAndAuditsUpdate() throws Exception {
        authorizeAdmin();
        LocalityEntity locality = locality(7L, "Avalahalli");
        when(localityRepository.findById(7L)).thenReturn(Optional.of(locality));
        when(localityRepository.save(any(LocalityEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(authService.validateTokenAndGetClaims("Bearer admin-token"))
                .thenReturn(new AuthService.TokenClaims("admin@example.org", "ADMIN"));

        mockMvc.perform(patch("/api/v2/admin/localities/7/catchment")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"catchmentRadiusKm":3.5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.name").value("Avalahalli"))
                .andExpect(jsonPath("$.catchmentRadiusKm").value(3.5));

        assertEquals(3.5, locality.getCatchmentRadiusKm());
        verify(auditService).record(
                new AuthService.TokenClaims("admin@example.org", "ADMIN"),
                "UPDATE", "Locality", 7L, "Updated catchment radius to 3.5 km");
    }

    @Test
    void catchmentRejectsValuesOutsideSupportedRange() throws Exception {
        authorizeAdmin();
        for (String radius : new String[] {"0.49", "25.01", "null"}) {
            mockMvc.perform(patch("/api/v2/admin/localities/7/catchment")
                            .header("Authorization", "Bearer admin-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"catchmentRadiusKm\":" + radius + "}"))
                    .andExpect(status().isBadRequest());
        }
    }

    private void authorizeAdmin() {
        when(authService.isValidBearerToken("Bearer admin-token")).thenReturn(true);
        when(authService.requireRole("Bearer admin-token", Set.of("ADMIN")))
                .thenReturn(true);
    }

    private static LocalityEntity locality(Long id, String name) {
        LocalityEntity locality = new LocalityEntity();
        locality.setId(id);
        locality.setName(name);
        return locality;
    }
}
