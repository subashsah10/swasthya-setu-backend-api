package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/camps")
public class HealthCampController {

    private static final Set<String> ALLOWED_ROLES = Set.of("NGO", "ADMIN");
    private final HealthCampRepository campRepository;
    private final AuthService authService;
    private final AuditService auditService;

    public HealthCampController(
            HealthCampRepository campRepository,
            AuthService authService,
            AuditService auditService
    ) {
        this.campRepository = campRepository;
        this.authService = authService;
        this.auditService = auditService;
    }

    @GetMapping
    public List<HealthCampEntity> getCamps(
            @RequestParam(required = false) String locality,
            @RequestParam(defaultValue = "false") boolean upcomingOnly
    ) {
        return campRepository.findAll().stream()
                .filter(HealthCampEntity::isActive)
                .filter(camp -> locality == null || locality.isBlank()
                        || (camp.getLocality() != null
                        && camp.getLocality().equalsIgnoreCase(locality.trim())))
                .filter(camp -> !upcomingOnly || (camp.getCampDate() != null
                        && !camp.getCampDate().isBefore(LocalDate.now())))
                .toList();
    }

    @PostMapping
    public ResponseEntity<?> createCamp(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @RequestBody(required = false) HealthCampEntity camp
    ) {
        AuthService.TokenClaims actor = authorize(authorizationHeader);
        if (actor == null) return unauthorizedOrForbidden(authorizationHeader);
        if (camp == null || blank(camp.getTitle()) || blank(camp.getLocality())) {
            return ResponseEntity.badRequest().body(
                    Map.of("error", "title and locality are required")
            );
        }
        if (camp.getStatus() == null) {
            camp.setStatus(CampStatus.PLANNED);
        }
        camp.setDemoData(false);
        HealthCampEntity saved = campRepository.save(camp);
        auditService.record(actor, "CREATE", "HealthCamp", saved.getId(), saved.getTitle());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteCamp(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @PathVariable Long id
    ) {
        AuthService.TokenClaims actor = authorize(authorizationHeader);
        if (actor == null) return unauthorizedOrForbidden(authorizationHeader);
        Optional<HealthCampEntity> existing = campRepository.findById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        campRepository.delete(existing.get());
        auditService.record(actor, "DELETE", "HealthCamp", id, existing.get().getTitle());
        return ResponseEntity.noContent().build();
    }

    private AuthService.TokenClaims authorize(String authorizationHeader) {
        AuthService.TokenClaims claims =
                authService.validateTokenAndGetClaims(authorizationHeader);
        return claims != null && ALLOWED_ROLES.contains(claims.role()) ? claims : null;
    }

    private ResponseEntity<Map<String, String>> unauthorizedOrForbidden(
            String authorizationHeader
    ) {
        if (authService.validateTokenAndGetClaims(authorizationHeader) == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", "Forbidden"));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
