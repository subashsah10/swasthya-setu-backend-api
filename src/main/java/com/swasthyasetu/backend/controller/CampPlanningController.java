package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.planning.CampPlanningResult;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.CampPlanningService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v2/camps")
public class CampPlanningController {

    private static final Set<String> ALLOWED_ROLES = Set.of("NGO", "ADMIN");
    private final AuthService authService;
    private final CampPlanningService campPlanningService;

    public CampPlanningController(
            AuthService authService,
            CampPlanningService campPlanningService
    ) {
        this.authService = authService;
        this.campPlanningService = campPlanningService;
    }

    @PostMapping("/recommendations")
    public ResponseEntity<?> recommendations(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody CampRecommendationRequest request
    ) {
        if (!authService.isValidBearerToken(authorization)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        if (!authService.requireRole(authorization, ALLOWED_ROLES)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden"));
        }
        if (request == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Request body is required"));
        }

        CampPlanningResult result = campPlanningService.recommend(
                request.campsAvailable(),
                request.includeDemo()
        );
        return ResponseEntity.ok(new CampRecommendationResponse(
                result.recommendations(),
                result.assumptions(),
                result.nonCampNeeds()
        ));
    }
}
