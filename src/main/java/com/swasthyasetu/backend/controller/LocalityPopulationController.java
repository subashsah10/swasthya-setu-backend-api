package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/v2/admin/localities")
public class LocalityPopulationController {

    private final AuthService authService;
    private final LocalityRepository localityRepository;

    public LocalityPopulationController(
            AuthService authService,
            LocalityRepository localityRepository
    ) {
        this.authService = authService;
        this.localityRepository = localityRepository;
    }

    @PatchMapping("/{id}/population")
    public ResponseEntity<?> updatePopulation(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id,
            @Valid @RequestBody PopulationRequest request
    ) {
        if (!authService.isValidBearerToken(authorization)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        if (!authService.requireRole(authorization, Set.of("ADMIN"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden"));
        }
        if (request == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Request body is required"));
        }

        Optional<LocalityEntity> existing = localityRepository.findById(id);
        if (existing.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        LocalityEntity locality = existing.get();
        locality.setPopulation(request.population());
        locality.setPopulationYear(request.populationYear());
        LocalityEntity saved = localityRepository.save(locality);
        return ResponseEntity.ok(new PopulationResponse(
                saved.getId(),
                saved.getName(),
                saved.getPopulation(),
                saved.getPopulationYear()
        ));
    }

    public record PopulationRequest(
            @Positive Integer population,
            @Min(1900) @Max(2100) Integer populationYear
    ) {}

    public record PopulationResponse(
            Long id,
            String name,
            Integer population,
            Integer populationYear
    ) {}
}
