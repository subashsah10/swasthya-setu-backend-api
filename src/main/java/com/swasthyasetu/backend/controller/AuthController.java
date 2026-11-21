package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.AuthService.LoginResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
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

    public record LoginRequest(String email, String password) {}

    public record LoginResponse(
            String token,
            String email,
            String organizationName,
            String role
    ) {}
}
