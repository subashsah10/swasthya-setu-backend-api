package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.NeedSnapshotEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v2")
public class NeedTrendController {

    private final NeedSnapshotRepository snapshotRepository;
    private final LocalityRepository localityRepository;
    private final NeedSnapshotService snapshotService;
    private final AuthService authService;

    public NeedTrendController(
            NeedSnapshotRepository snapshotRepository,
            LocalityRepository localityRepository,
            NeedSnapshotService snapshotService,
            AuthService authService
    ) {
        this.snapshotRepository = snapshotRepository;
        this.localityRepository = localityRepository;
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

        return trendData(snapshots, false);
    }

    @GetMapping("/analytics/trends")
    public ResponseEntity<?> trends(
            @RequestParam(defaultValue = "12") int weeks,
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}")
            boolean includeDemo
    ) {
        if (weeks < 1 || weeks > 26) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "weeks must be between 1 and 26"
            ));
        }

        LocalDate cutoff = LocalDate.now(java.time.ZoneOffset.UTC).minusWeeks(weeks);
        List<NeedSnapshotEntity> snapshots = includeDemo
                ? snapshotRepository
                        .findByDemoDataTrueAndSnapshotDateGreaterThanEqualOrderByLocalityAscSnapshotDateAsc(
                                cutoff)
                : snapshotRepository
                        .findByDemoDataFalseAndSnapshotDateGreaterThanEqualOrderByLocalityAscSnapshotDateAsc(
                                cutoff);
        Map<String, List<NeedSnapshotEntity>> snapshotsByLocality = snapshots.stream()
                .collect(Collectors.groupingBy(
                        snapshot -> snapshot.getLocality().toLowerCase(Locale.ROOT),
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        List<Map<String, Object>> localityTrends = localityRepository.findByActiveTrue()
                .stream()
                .map(locality -> localityTrend(locality, snapshotsByLocality))
                .toList();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("generatedAt", Instant.now().toString());
        response.put("weeks", weeks);
        response.put("localities", localityTrends);
        return ResponseEntity.ok(response);
    }

    private Map<String, Object> localityTrend(
            LocalityEntity locality,
            Map<String, List<NeedSnapshotEntity>> snapshotsByLocality
    ) {
        List<NeedSnapshotEntity> snapshots = snapshotsByLocality.getOrDefault(
                locality.getName().toLowerCase(Locale.ROOT), List.of());
        Map<String, Object> response = trendData(snapshots, true);
        Map<String, Object> localityResponse = new LinkedHashMap<>();
        localityResponse.put("locality", locality.getName());
        localityResponse.put("change4w", response.get("change4w"));
        localityResponse.put("series", response.get("series"));
        return localityResponse;
    }

    private Map<String, Object> trendData(
            List<NeedSnapshotEntity> snapshots,
            boolean ascending
    ) {
        Comparator<NeedSnapshotEntity> byDate =
                Comparator.comparing(NeedSnapshotEntity::getSnapshotDate);
        List<NeedSnapshotEntity> orderedSnapshots = snapshots.stream()
                .sorted(ascending ? byDate : byDate.reversed())
                .toList();

        List<Map<String, Object>> series = new ArrayList<>();
        for (NeedSnapshotEntity snapshot : orderedSnapshots) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", snapshot.getSnapshotDate());
            point.put("smoothedRate", snapshot.getSmoothedRate());
            point.put("ciLow", snapshot.getCiLow());
            point.put("ciHigh", snapshot.getCiHigh());
            point.put("responseCount", snapshot.getResponseCount());
            series.add(point);
        }

        NeedSnapshotEntity latest = orderedSnapshots.isEmpty() ? null
                : orderedSnapshots.get(ascending ? orderedSnapshots.size() - 1 : 0);
        Double nowRate = latest == null ? null : latest.getSmoothedRate();
        Double fourWeeksAgo = snapshots.stream()
                .filter(snapshot -> snapshot.getSnapshotDate()
                        .isBefore(LocalDate.now(java.time.ZoneOffset.UTC).minusDays(25)))
                .max(byDate)
                .map(NeedSnapshotEntity::getSmoothedRate)
                .orElse(null);
        if (fourWeeksAgo == null) {
            fourWeeksAgo = snapshots.stream()
                    .filter(snapshot -> snapshot.getSnapshotDate()
                            .isBefore(LocalDate.now(java.time.ZoneOffset.UTC).minusDays(21)))
                    .max(byDate)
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
