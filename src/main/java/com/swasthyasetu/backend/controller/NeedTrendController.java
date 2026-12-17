package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.NeedSnapshotEntity;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.service.AuthService;
import com.swasthyasetu.backend.service.NeedSnapshotService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2")
public class NeedTrendController {

    private final NeedSnapshotRepository snapshotRepository;
    private final NeedSnapshotService snapshotService;
    private final AuthService authService;

    public NeedTrendController(
            NeedSnapshotRepository snapshotRepository,
            NeedSnapshotService snapshotService,
            AuthService authService
    ) {
        this.snapshotRepository = snapshotRepository;
        this.snapshotService = snapshotService;
        this.authService = authService;
    }

    @GetMapping("/analytics/localities/{name}/trend")
    public Map<String, Object> trend(
            @PathVariable String name,
            @RequestParam(defaultValue = "12") int weeks,
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}")
            boolean includeDemo
    ) {
        snapshotService.ensureLazySnapshot();
        LocalDate cutoff = LocalDate.now(java.time.ZoneOffset.UTC).minusWeeks(weeks);
        List<NeedSnapshotEntity> snapshots = snapshotRepository
                .findByLocalityIgnoreCaseAndDemoDataOrderBySnapshotDateDesc(name, includeDemo)
                .stream()
                .filter(snapshot -> !snapshot.getSnapshotDate().isBefore(cutoff))
                .toList();

        List<Map<String, Object>> series = new ArrayList<>();
        for (NeedSnapshotEntity snapshot : snapshots) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", snapshot.getSnapshotDate());
            point.put("smoothedRate", snapshot.getSmoothedRate());
            point.put("ciLow", snapshot.getCiLow());
            point.put("ciHigh", snapshot.getCiHigh());
            point.put("responseCount", snapshot.getResponseCount());
            series.add(point);
        }

        Double nowRate = snapshots.isEmpty() ? null : snapshots.get(0).getSmoothedRate();
        Double fourWeeksAgo = snapshots.stream()
                .filter(snapshot -> snapshot.getSnapshotDate()
                        .isBefore(LocalDate.now(java.time.ZoneOffset.UTC).minusDays(25)))
                .findFirst()
                .map(NeedSnapshotEntity::getSmoothedRate)
                .orElse(null);
        if (fourWeeksAgo == null) {
            fourWeeksAgo = snapshots.stream()
                    .filter(snapshot -> snapshot.getSnapshotDate()
                            .isBefore(LocalDate.now(java.time.ZoneOffset.UTC).minusDays(21)))
                    .findFirst()
                    .map(NeedSnapshotEntity::getSmoothedRate)
                    .orElse(null);
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("series", series);
        response.put("change4w",
                nowRate == null || fourWeeksAgo == null ? null : nowRate - fourWeeksAgo);
        return response;
    }

    @PostMapping("/admin/snapshots/backfill")
    public ResponseEntity<?> backfill(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "12") int weeks
    ) {
        AuthService.TokenClaims claims =
                authService.validateTokenAndGetClaims(authorization);
        if (claims == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        if (!"ADMIN".equals(claims.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden"));
        }
        snapshotService.backfill(weeks);
        return ResponseEntity.ok(Map.of("weeks", weeks));
    }
}
