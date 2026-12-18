package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.ImpactService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
public class ImpactController {

    private static final Set<String> ALLOWED_ROLES = Set.of("NGO", "ADMIN");

    private final AuthService authService;
    private final ImpactService impactService;

    public ImpactController(AuthService authService, ImpactService impactService) {
        this.authService = authService;
        this.impactService = impactService;
    }

    @GetMapping("/api/v2/camps/{id}/impact")
    public ResponseEntity<?> impact(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id
    ) {
        ResponseEntity<Map<String, String>> authorizationError = authorize(authorization);
        if (authorizationError != null) {
            return authorizationError;
        }
        try {
            return ResponseEntity.ok(impactService.impactFor(id));
        } catch (ImpactService.CampNotFoundException exception) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/api/v2/public/impact-feed")
    public List<PublicImpactFeedItem> publicImpactFeed(
            @RequestParam(
                    defaultValue = "${app.analytics.include-demo-default:false}"
            ) boolean includeDemo
    ) {
        return impactService.publicImpactFeed(includeDemo);
    }

    private ResponseEntity<Map<String, String>> authorize(String authorization) {
        if (authService.validateTokenAndGetClaims(authorization) == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        if (!authService.requireRole(authorization, ALLOWED_ROLES)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden"));
        }
        return null;
    }
}
