package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.service.NeedAnalyticsService;
import com.swasthyasetu.backend.service.NeedSnapshotService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/analytics")
public class NeedAnalyticsController {

    private final NeedAnalyticsService service;
    private final NeedSnapshotService snapshotService;

    public NeedAnalyticsController(
            NeedAnalyticsService service,
            NeedSnapshotService snapshotService
    ) {
        this.service = service;
        this.snapshotService = snapshotService;
    }

    @GetMapping("/localities")
    public List<NeedAnalyticsService.LocalityNeedView> localities(
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}")
            boolean includeDemo
    ) {
        snapshotService.ensureLazySnapshot();
        return service.localities(includeDemo, null, null);
    }

    @GetMapping("/localities/{name}")
    public ResponseEntity<?> locality(
            @PathVariable String name,
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}")
            boolean includeDemo
    ) {
        snapshotService.ensureLazySnapshot();
        return ResponseEntity.ok(service.locality(name, includeDemo));
    }

    @GetMapping("/compare")
    public List<NeedAnalyticsService.LocalityNeedView> compare(
            @RequestParam String localities,
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}")
            boolean includeDemo
    ) {
        snapshotService.ensureLazySnapshot();
        List<String> requested = Arrays.stream(localities.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
        return requested.stream()
                .map(name -> service.locality(name, includeDemo))
                .toList();
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(
            @RequestParam(defaultValue = "${app.analytics.include-demo-default:false}")
            boolean includeDemo
    ) {
        snapshotService.ensureLazySnapshot();
        return service.summary(includeDemo);
    }
}
