package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.HealthcareResourceEntity;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/resources")
public class ResourceController {

    private static final Set<String> ADMIN_ROLE = Set.of("ADMIN");
    private final HealthcareResourceRepository resourceRepository;
    private final AuthService authService;
    private final AuditService auditService;

    public ResourceController(
            HealthcareResourceRepository resourceRepository,
            AuthService authService,
            AuditService auditService
    ) {
        this.resourceRepository = resourceRepository;
        this.authService = authService;
        this.auditService = auditService;
    }

    @GetMapping
    public List<HealthcareResourceEntity> getResources(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String locality,
            @RequestParam(defaultValue = "false") boolean verifiedOnly
    ) {
        return resourceRepository.findAll().stream()
                .filter(HealthcareResourceEntity::isActive)
                .filter(resource -> !verifiedOnly || resource.isVerified())
                .filter(resource -> matches(resource.getCategory(), category))
                .filter(resource -> matches(resource.getLocality(), locality))
                .filter(resource -> search == null || search.isBlank()
                        || contains(resource.getName(), search)
                        || contains(resource.getCategory(), search)
                        || contains(resource.getLocality(), search)
                        || contains(resource.getAddress(), search))
                .toList();
    }

    @PostMapping("/suggest")
    public ResponseEntity<?> suggestResource(
            @RequestBody(required = false) HealthcareResourceEntity suggestion
    ) {
        if (suggestion == null || blank(suggestion.getName())
                || blank(suggestion.getCategory()) || blank(suggestion.getLocality())) {
            return ResponseEntity.badRequest().body(
                    Map.of("error", "name, category, and locality are required")
            );
        }
        suggestion.setVerified(false);
        suggestion.setLastVerifiedDate(null);
        suggestion.setActive(true);
        suggestion.setDemoData(false);
        HealthcareResourceEntity saved = resourceRepository.save(suggestion);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping
    public ResponseEntity<?> createResource(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @RequestBody(required = false) HealthcareResourceEntity resource
    ) {
        AuthService.TokenClaims actor = authorizeAdmin(authorizationHeader);
        if (actor == null) return unauthorizedOrForbidden(authorizationHeader);
        if (resource == null || blank(resource.getName())
                || blank(resource.getCategory()) || blank(resource.getLocality())) {
            return ResponseEntity.badRequest().body(
                    Map.of("error", "name, category, and locality are required")
            );
        }
        resource.setDemoData(false);
        if (resource.isVerified() && resource.getLastVerifiedDate() == null) {
            resource.setLastVerifiedDate(LocalDate.now());
        }
        HealthcareResourceEntity saved = resourceRepository.save(resource);
        auditService.record(actor, "CREATE", "HealthcareResource", saved.getId(), saved.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateResource(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @PathVariable Long id,
            @RequestBody(required = false) HealthcareResourceEntity update
    ) {
        AuthService.TokenClaims actor = authorizeAdmin(authorizationHeader);
        if (actor == null) return unauthorizedOrForbidden(authorizationHeader);
        if (update == null) return ResponseEntity.badRequest().build();

        Optional<HealthcareResourceEntity> existing = resourceRepository.findById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        HealthcareResourceEntity resource = existing.get();
        resource.setName(update.getName());
        resource.setCategory(update.getCategory());
        resource.setLocality(update.getLocality());
        resource.setAddress(update.getAddress());
        resource.setLatitude(update.getLatitude());
        resource.setLongitude(update.getLongitude());
        resource.setContactInfo(update.getContactInfo());
        resource.setWebsite(update.getWebsite());
        resource.setOperatingHours(update.getOperatingHours());
        resource.setVerified(update.isVerified());
        resource.setLastVerifiedDate(update.getLastVerifiedDate());
        resource.setActive(update.isActive());
        HealthcareResourceEntity saved = resourceRepository.save(resource);
        auditService.record(actor, "UPDATE", "HealthcareResource", id, saved.getName());
        return ResponseEntity.ok(saved);
    }

    @PatchMapping("/{id}/verify")
    public ResponseEntity<?> verifyResource(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @PathVariable Long id
    ) {
        AuthService.TokenClaims actor = authorizeAdmin(authorizationHeader);
        if (actor == null) return unauthorizedOrForbidden(authorizationHeader);
        Optional<HealthcareResourceEntity> existing = resourceRepository.findById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        HealthcareResourceEntity resource = existing.get();
        resource.setVerified(true);
        resource.setLastVerifiedDate(LocalDate.now());
        HealthcareResourceEntity saved = resourceRepository.save(resource);
        auditService.record(actor, "VERIFY", "HealthcareResource", id, saved.getName());
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteResource(
            @RequestHeader(value = "Authorization", required = false)
            String authorizationHeader,
            @PathVariable Long id
    ) {
        AuthService.TokenClaims actor = authorizeAdmin(authorizationHeader);
        if (actor == null) return unauthorizedOrForbidden(authorizationHeader);
        Optional<HealthcareResourceEntity> resource = resourceRepository.findById(id);
        if (resource.isEmpty()) return ResponseEntity.notFound().build();
        resourceRepository.delete(resource.get());
        auditService.record(
                actor,
                "DELETE",
                "HealthcareResource",
                id,
                resource.get().getName()
        );
        return ResponseEntity.noContent().build();
    }

    private AuthService.TokenClaims authorizeAdmin(String authorizationHeader) {
        AuthService.TokenClaims claims =
                authService.validateTokenAndGetClaims(authorizationHeader);
        return claims != null && ADMIN_ROLE.contains(claims.role()) ? claims : null;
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

    private static boolean matches(String actual, String expected) {
        return expected == null || expected.isBlank()
                || (actual != null && actual.equalsIgnoreCase(expected.trim()));
    }

    private static boolean contains(String actual, String query) {
        return actual != null
                && actual.toLowerCase(Locale.ROOT)
                        .contains(query.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
