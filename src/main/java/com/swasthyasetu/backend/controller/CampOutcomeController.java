package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.CampOutcomeService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/v2/camps/{id}/outcome")
public class CampOutcomeController {

    private static final Set<String> ALLOWED_ROLES = Set.of("NGO", "ADMIN");

    private final AuthService authService;
    private final CampOutcomeService campOutcomeService;

    public CampOutcomeController(
            AuthService authService,
            CampOutcomeService campOutcomeService
    ) {
        this.authService = authService;
        this.campOutcomeService = campOutcomeService;
    }

    @PostMapping
    public ResponseEntity<?> reportOutcome(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CampOutcomeRequest request
    ) {
        Authorization authorizationResult = authorize(authorization);
        if (authorizationResult.error() != null) {
            return authorizationResult.error();
        }
        if (request == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Request body is required"));
        }

        try {
            CampOutcomeResponse response = campOutcomeService.reportOutcome(
                    id, request, authorizationResult.claims());
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (CampOutcomeService.CampNotFoundException exception) {
            return ResponseEntity.notFound().build();
        } catch (CampOutcomeService.CampOutcomeAlreadyExistsException exception) {
            return conflict();
        } catch (DataIntegrityViolationException exception) {
            if (campOutcomeService.hasOutcomeForCamp(id)) {
                return conflict();
            }
            throw exception;
        }
    }

    @GetMapping
    public ResponseEntity<?> getOutcome(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id
    ) {
        Authorization authorizationResult = authorize(authorization);
        if (authorizationResult.error() != null) {
            return authorizationResult.error();
        }
        Optional<CampOutcomeResponse> outcome = campOutcomeService.outcomeForCamp(id);
        return outcome.<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private Authorization authorize(String authorization) {
        AuthService.TokenClaims claims =
                authService.validateTokenAndGetClaims(authorization);
        if (claims == null) {
            return new Authorization(
                    null,
                    ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .body(Map.of("error", "Unauthorized"))
            );
        }
        if (!authService.requireRole(authorization, ALLOWED_ROLES)) {
            return new Authorization(
                    null,
                    ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body(Map.of("error", "Forbidden"))
            );
        }
        return new Authorization(claims, null);
    }

    private static ResponseEntity<Map<String, String>> conflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "An outcome already exists for this camp"));
    }

    private record Authorization(
            AuthService.TokenClaims claims,
            ResponseEntity<?> error
    ) {}
}
