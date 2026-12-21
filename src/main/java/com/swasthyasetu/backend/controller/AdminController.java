package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.AuditLogEntity;
import com.swasthyasetu.backend.ChgsConfigEntity;
import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.NgoUserEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.AuditLogRepository;
import com.swasthyasetu.backend.repository.ChgsConfigRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.NgoUserRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.AnalyticsService;
import com.swasthyasetu.backend.service.AuditService;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.DemoDataService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final Set<String> VALID_ROLES = Set.of("NGO", "ADMIN");
    private static final Set<String> VALID_REVIEW_STATUSES =
            Set.of("APPROVED", "FLAGGED", "DUPLICATE");

    private final AuthService authService;
    private final SurveyRepository surveyRepository;
    private final NgoUserRepository ngoUserRepository;
    private final ChgsConfigRepository chgsConfigRepository;
    private final LocalityRepository localityRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;
    private final DemoDataService demoDataService;

    public AdminController(
            AuthService authService,
            SurveyRepository surveyRepository,
            NgoUserRepository ngoUserRepository,
            ChgsConfigRepository chgsConfigRepository,
            LocalityRepository localityRepository,
            AuditLogRepository auditLogRepository,
            AuditService auditService,
            DemoDataService demoDataService
    ) {
        this.authService = authService;
        this.surveyRepository = surveyRepository;
        this.ngoUserRepository = ngoUserRepository;
        this.chgsConfigRepository = chgsConfigRepository;
        this.localityRepository = localityRepository;
        this.auditLogRepository = auditLogRepository;
        this.auditService = auditService;
        this.demoDataService = demoDataService;
    }

    @GetMapping("/surveys")
    public ResponseEntity<?> getSurveys(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        return ResponseEntity.ok(surveyRepository.findAll());
    }

    @DeleteMapping("/surveys/{id}")
    @Transactional
    public ResponseEntity<?> deleteSurvey(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        Optional<SurveyEntity> existing = surveyRepository.findById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        surveyRepository.delete(existing.get());
        auditService.record(check.claims(), "DELETE", "Survey", id, "Admin removed survey");
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/surveys/{id}/review")
    @Transactional
    public ResponseEntity<?> reviewSurvey(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id,
            @RequestBody(required = false) ReviewRequest request
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        if (request == null) return ResponseEntity.badRequest().build();

        Optional<SurveyEntity> existing = surveyRepository.findById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        SurveyEntity survey = existing.get();
        if (request.delete()) {
            surveyRepository.delete(survey);
            auditService.record(
                    check.claims(), "DELETE", "Survey", id, "Admin removed survey"
            );
            return ResponseEntity.ok(Map.of("deleted", true, "id", id));
        }
        if (request.reviewStatus() == null
                || !VALID_REVIEW_STATUSES.contains(request.reviewStatus())) {
            return ResponseEntity.badRequest().body(
                    Map.of("error", "reviewStatus must be APPROVED, FLAGGED, or DUPLICATE")
            );
        }
        survey.setReviewStatus(request.reviewStatus());
        SurveyEntity saved = surveyRepository.save(survey);
        auditService.record(
                check.claims(),
                "REVIEW",
                "Survey",
                id,
                "reviewStatus=" + saved.getReviewStatus()
        );
        return ResponseEntity.ok(saved);
    }

    @GetMapping("/users")
    public ResponseEntity<?> getUsers(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        return ResponseEntity.ok(ngoUserRepository.findAll().stream()
                .map(AdminController::userView)
                .toList());
    }

    @PostMapping("/users")
    public ResponseEntity<?> createUser(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) CreateUserRequest request
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        if (request == null || blank(request.email()) || blank(request.password())
                || blank(request.organizationName())
                || request.role() == null || !VALID_ROLES.contains(request.role())) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "email, password, organizationName, and valid role are required"
            ));
        }
        if (ngoUserRepository.findByEmailIgnoreCase(request.email().trim()).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "A user with this email already exists"));
        }

        NgoUserEntity user = new NgoUserEntity();
        user.setEmail(request.email().trim());
        user.setOrganizationName(request.organizationName().trim());
        user.setPasswordHash(authService.hashPassword(request.password()));
        user.setRole(request.role());
        user.setActive(true);
        NgoUserEntity saved = ngoUserRepository.save(user);
        auditService.record(check.claims(), "CREATE", "NgoUser", saved.getId(), saved.getEmail());
        return ResponseEntity.status(HttpStatus.CREATED).body(userView(saved));
    }

    @PatchMapping("/users/{id}/status")
    @Transactional
    public ResponseEntity<?> updateUserStatus(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id,
            @RequestBody(required = false) UserStatusRequest request
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        if (request == null || request.active() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "active is required"));
        }
        Optional<NgoUserEntity> existing = ngoUserRepository.findById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        NgoUserEntity user = existing.get();
        user.setActive(request.active());
        NgoUserEntity saved = ngoUserRepository.save(user);
        auditService.record(
                check.claims(),
                "STATUS",
                "NgoUser",
                id,
                "active=" + saved.getActive()
        );
        return ResponseEntity.ok(userView(saved));
    }

    @GetMapping("/chgs-config")
    public ResponseEntity<?> getChgsConfig(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        return ResponseEntity.ok(chgsConfigRepository.findAll().stream()
                .findFirst()
                .orElseGet(ChgsConfigEntity::new));
    }

    @PutMapping("/chgs-config")
    @Transactional
    public ResponseEntity<?> updateChgsConfig(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) ChgsConfigEntity update
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        if (update == null || !AnalyticsService.hasValidWeights(update)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error",
                    "The six weights must sum to 100 and minResponseThreshold must be at least 1"
            ));
        }

        ChgsConfigEntity config = chgsConfigRepository.findAll().stream()
                .findFirst()
                .orElseGet(ChgsConfigEntity::new);
        config.setNeedsWeight(update.getNeedsWeight());
        config.setAccessibilityWeight(update.getAccessibilityWeight());
        config.setAffordabilityWeight(update.getAffordabilityWeight());
        config.setTransportationWeight(update.getTransportationWeight());
        config.setResourceAvailabilityWeight(update.getResourceAvailabilityWeight());
        config.setAwarenessWeight(update.getAwarenessWeight());
        config.setMinResponseThreshold(update.getMinResponseThreshold());
        ChgsConfigEntity saved = chgsConfigRepository.save(config);
        auditService.record(check.claims(), "UPDATE", "ChgsConfig", saved.getId(), "Updated weights");
        return ResponseEntity.ok(saved);
    }

    @GetMapping("/localities")
    public ResponseEntity<?> getLocalities(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        return ResponseEntity.ok(localityRepository.findAll());
    }

    @PostMapping("/localities")
    @Transactional
    public ResponseEntity<?> saveLocality(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) LocalityEntity request
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        if (request == null || blank(request.getName())) {
            return ResponseEntity.badRequest().body(Map.of("error", "name is required"));
        }
        LocalityEntity locality = request.getId() == null
                ? localityRepository.findByNameIgnoreCase(request.getName().trim())
                        .orElseGet(LocalityEntity::new)
                : localityRepository.findById(request.getId())
                        .orElseGet(LocalityEntity::new);
        boolean isNew = locality.getId() == null;
        locality.setName(request.getName().trim());
        locality.setLatitude(request.getLatitude());
        locality.setLongitude(request.getLongitude());
        if (isNew) {
            locality.setDemoData(false);
        }
        LocalityEntity saved = localityRepository.save(locality);
        auditService.record(
                check.claims(),
                isNew ? "CREATE" : "UPDATE",
                "Locality",
                saved.getId(),
                saved.getName()
        );
        return ResponseEntity.ok(saved);
    }

    @PostMapping("/demo/reset")
    @Transactional
    public ResponseEntity<?> resetDemo(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        int seeded = demoDataService.resetDemoSurveys();
        auditService.record(
                check.claims(),
                "RESET_DEMO",
                "Survey",
                null,
                "Re-seeded " + seeded + " demo survey records"
        );
        return ResponseEntity.ok(Map.of("seededDemoSurveys", seeded));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<?> getAuditLogs(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthCheck check = authorizeAdmin(authorization);
        if (check.error() != null) return check.error();
        List<AuditLogEntity> logs = auditLogRepository.findAll().stream()
                .sorted(Comparator.comparing(
                        AuditLogEntity::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .limit(100)
                .toList();
        return ResponseEntity.ok(logs);
    }

    private AuthCheck authorizeAdmin(String authorization) {
        AuthService.TokenClaims claims =
                authService.validateTokenAndGetClaims(authorization);
        if (claims == null) {
            return new AuthCheck(
                    null,
                    ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .body(Map.of("error", "Unauthorized"))
            );
        }
        if (!"ADMIN".equals(claims.role())) {
            return new AuthCheck(
                    null,
                    ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body(Map.of("error", "Forbidden"))
            );
        }
        return new AuthCheck(claims, null);
    }

    private static UserView userView(NgoUserEntity user) {
        return new UserView(
                user.getId(),
                user.getEmail(),
                user.getOrganizationName(),
                user.getRole(),
                user.getActive()
        );
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private record AuthCheck(
            AuthService.TokenClaims claims,
            ResponseEntity<?> error
    ) {}

    public record ReviewRequest(String reviewStatus, boolean delete) {}
    public record CreateUserRequest(
            String email,
            String password,
            String organizationName,
            String role
    ) {}
    public record UserStatusRequest(Boolean active) {}
    public record UserView(
            Long id,
            String email,
            String organizationName,
            String role,
            Boolean active
    ) {}
}
