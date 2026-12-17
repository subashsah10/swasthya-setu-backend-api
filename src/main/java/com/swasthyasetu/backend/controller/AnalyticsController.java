package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.service.AnalyticsService;
import com.swasthyasetu.backend.service.AuthService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final AuthService authService;

    public AnalyticsController(
            AnalyticsService analyticsService,
            AuthService authService
    ) {
        this.analyticsService = analyticsService;
        this.authService = authService;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}") boolean includeDemo,
            @RequestParam(required = false) String locality,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        return analyticsService.getSummary(includeDemo, locality, fromDate, toDate);
    }

    @GetMapping("/localities")
    public List<AnalyticsService.LocalityAnalytics> localities(
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}") boolean includeDemo,
            @RequestParam(required = false) String locality,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        return analyticsService.getLocalities(includeDemo, locality, fromDate, toDate);
    }

    @GetMapping("/compare")
    public ResponseEntity<?> compare(
            @RequestParam String localities,
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}") boolean includeDemo,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        List<String> requested = Arrays.stream(localities.split(","))
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .distinct()
                .toList();
        if (requested.size() < 2) {
            return ResponseEntity.badRequest().body(
                    Map.of("error", "Provide at least two comma-separated localities")
            );
        }
        return ResponseEntity.ok(
                analyticsService.compare(requested, includeDemo, fromDate, toDate)
        );
    }

    @GetMapping("/export/csv")
    public ResponseEntity<?> exportCsv(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}") boolean includeDemo,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        AuthService.TokenClaims claims =
                authService.validateTokenAndGetClaims(authorizationHeader);
        if (claims == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        if (!Set.of("NGO", "ADMIN").contains(claims.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden"));
        }

        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"chgs-locality-report.csv\""
                )
                .body(analyticsService.exportCsv(includeDemo, fromDate, toDate));
    }
}
