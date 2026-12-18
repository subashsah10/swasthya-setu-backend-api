package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.AuditLogEntity;
import com.swasthyasetu.backend.NgoUserEntity;
import com.swasthyasetu.backend.repository.AuditLogRepository;
import com.swasthyasetu.backend.repository.NgoUserRepository;
import com.swasthyasetu.backend.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthPasswordChangeControllerTest {

    private static final String NGO_EMAIL = "password-change-ngo@example.org";
    private static final String ADMIN_EMAIL = "password-change-admin@example.org";
    private static final String CURRENT_PASSWORD = "CurrentSecure42!";
    private static final String NEW_PASSWORD = "NewSecurePassword#2025";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NgoUserRepository ngoUserRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private AuthService authService;

    @BeforeEach
    void setUpAccounts() {
        saveUser(NGO_EMAIL, "NGO");
        saveUser(ADMIN_EMAIL, "ADMIN");
    }

    @Test
    void ngoAndAdminCanChangePasswordAndAuditDoesNotContainPasswords() throws Exception {
        for (String[] account : List.of(
                new String[]{NGO_EMAIL, "203.0.113.21"},
                new String[]{ADMIN_EMAIL, "203.0.113.22"}
        )) {
            String email = account[0];
            String token = tokenFor(email);

            mockMvc.perform(post("/api/auth/change-password")
                            .header("Authorization", "Bearer " + token)
                    .with(remoteAddr(account[1]))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body(CURRENT_PASSWORD, NEW_PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value("Password updated"));

            assertNotNull(authService.validateTokenAndGetClaims("Bearer " + token));
            assertTrue(authService.authenticate(email, CURRENT_PASSWORD).isEmpty());
            assertTrue(authService.authenticate(email, NEW_PASSWORD).isPresent());
            List<AuditLogEntity> entries = auditLogRepository.findAll().stream()
                    .filter(entry -> "CHANGE_PASSWORD".equals(entry.getAction()))
                    .filter(entry -> email.equals(entry.getActorEmail()))
                    .toList();
            assertFalse(entries.isEmpty());
            assertTrue(entries.stream().allMatch(entry ->
                    !entry.getDetails().contains(CURRENT_PASSWORD)
                            && !entry.getDetails().contains(NEW_PASSWORD)));
        }
    }

    @Test
    void rejectsIncorrectCurrentPasswordWithUnauthorized() throws Exception {
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + tokenFor(NGO_EMAIL))
                        .with(remoteAddr("203.0.113.23"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("IncorrectCurrent42!", NEW_PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Current password is incorrect"));
    }

    @Test
    void rejectsWeakNewPassword() throws Exception {
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + tokenFor(NGO_EMAIL))
                        .with(remoteAddr("203.0.113.24"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(CURRENT_PASSWORD, "short")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAdmin123AsNewPassword() throws Exception {
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + tokenFor(NGO_EMAIL))
                        .with(remoteAddr("203.0.113.25"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(CURRENT_PASSWORD, "admin123")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnauthenticatedPasswordChange() throws Exception {
        mockMvc.perform(post("/api/auth/change-password")
                        .with(remoteAddr("203.0.113.26"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(CURRENT_PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsSamePasswordAsCurrent() throws Exception {
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + tokenFor(NGO_EMAIL))
                        .with(remoteAddr("203.0.113.27"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(CURRENT_PASSWORD, CURRENT_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("New password must differ from the current password"));
    }

    @Test
    void limitsPasswordChangeAttemptsToFivePerMinutePerIp() throws Exception {
        String token = tokenFor(NGO_EMAIL);
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/auth/change-password")
                            .header("Authorization", "Bearer " + token)
                            .with(remoteAddr("198.51.100.51"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("IncorrectCurrent42!", NEW_PASSWORD)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .with(remoteAddr("198.51.100.51"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("IncorrectCurrent42!", NEW_PASSWORD)))
                .andExpect(status().isTooManyRequests());
    }

    private void saveUser(String email, String role) {
        NgoUserEntity user = ngoUserRepository.findByEmailIgnoreCase(email)
                .orElseGet(NgoUserEntity::new);
        user.setEmail(email);
        user.setOrganizationName("Password change test");
        user.setRole(role);
        user.setActive(true);
        user.setPasswordHash(authService.hashPassword(CURRENT_PASSWORD));
        ngoUserRepository.save(user);
    }

    private String tokenFor(String email) {
        return authService.authenticate(email, CURRENT_PASSWORD)
                .orElseThrow()
                .token();
    }

    private static String body(String currentPassword, String newPassword) {
        return "{\"currentPassword\":\"" + currentPassword
                + "\",\"newPassword\":\"" + newPassword + "\"}";
    }

    private static RequestPostProcessor remoteAddr(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }
}
