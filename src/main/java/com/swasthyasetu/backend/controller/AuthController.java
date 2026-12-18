package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.AuthService.LoginResult;
import com.swasthyasetu.backend.service.AuthService.PasswordChangeResult;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.SubmissionGuard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuditService auditService;
    private final SubmissionGuard submissionGuard;

    public AuthController(
            AuthService authService,
            AuditService auditService,
            SubmissionGuard submissionGuard
    ) {
        this.authService = authService;
        this.auditService = auditService;
        this.submissionGuard = submissionGuard;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody(required = false) LoginRequest request) {
        Optional<LoginResult> result = request == null
                ? Optional.empty()
                : authService.authenticate(request.email(), request.password());

        if (result.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid email or password"));
        }

        LoginResult login = result.get();
        return ResponseEntity.ok(new LoginResponse(
                login.token(),
                login.email(),
                login.organizationName(),
                login.role()
        ));
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @RequestBody(required = false) ChangePasswordRequest requestBody,
            HttpServletRequest request
    ) {
        if (!authService.requireRole(authorizationHeader, Set.of("NGO", "ADMIN"))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        var claims = authService.validateTokenAndGetClaims(authorizationHeader);
        if (claims == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        if (!submissionGuard.allowPasswordChange(request.getRemoteAddr(), Instant.now())) {
            return ResponseEntity.status(429)
                    .body(Map.of("error", "Password change limit exceeded; try again in a minute"));
        }
        if (requestBody == null
                || requestBody.newPassword() == null
                || requestBody.newPassword().isBlank()
                || requestBody.newPassword().length() < 12
                || "admin123".equalsIgnoreCase(requestBody.newPassword())) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "New password must contain at least 12 characters"
            ));
        }

        PasswordChangeResult result = authService.changePassword(
                claims.email(),
                requestBody.currentPassword(),
                requestBody.newPassword()
        );
        if (result == PasswordChangeResult.INVALID_CURRENT_PASSWORD) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Current password is incorrect"));
        }
        if (result == PasswordChangeResult.SAME_PASSWORD) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "New password must differ from the current password"));
        }

        auditService.record(
                claims,
                "CHANGE_PASSWORD",
                "NgoUser",
                claims.email(),
                "Password updated"
        );
        return ResponseEntity.ok(Map.of("message", "Password updated"));
    }

    public record LoginRequest(String email, String password) {}

    public record ChangePasswordRequest(String currentPassword, String newPassword) {}

    public record LoginResponse(
            String token,
            String email,
            String organizationName,
            String role
    ) {}
}
