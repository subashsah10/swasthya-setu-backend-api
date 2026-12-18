package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;
import com.swasthyasetu.backend.KnowsFreeServices;
import com.swasthyasetu.backend.NearbyFacility;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.SupportPreference;
import com.swasthyasetu.backend.TravelTimeBand;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import com.swasthyasetu.backend.service.SubmissionGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.AssertTrue;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/v2/surveys")
public class SurveyV2Controller {

    private final SurveyRepository surveyRepository;
    private final LocalityRepository localityRepository;
    private final SubmissionGuard submissionGuard;

    public SurveyV2Controller(
            SurveyRepository surveyRepository,
            LocalityRepository localityRepository,
            SubmissionGuard submissionGuard
    ) {
        this.surveyRepository = surveyRepository;
        this.localityRepository = localityRepository;
        this.submissionGuard = submissionGuard;
    }

    @PostMapping
    public ResponseEntity<?> submit(
            @Valid @RequestBody SurveyV2Request requestBody,
            HttpServletRequest request
    ) {
        if (requestBody.website() != null && !requestBody.website().isBlank()) {
            return ResponseEntity.ok(Map.of("submissionRef", "SS-BOT"));
        }
        if (!submissionGuard.allow(request.getRemoteAddr(), Instant.now())) {
            return ResponseEntity.status(429).body(
                    Map.of("error", "Submission limit exceeded; try again in a minute")
            );
        }
        if (localityRepository.findByNameIgnoreCaseAndActiveTrue(requestBody.locality()).isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Unknown locality"));
        }
        if (Boolean.FALSE.equals(requestBody.neededCare())) {
            // Needed-care-only fields are ignored for negative responses.
        } else {
            if (requestBody.careOutcome() == null) {
                return ResponseEntity.badRequest().body(
                        Map.of("error", "careOutcome is required when neededCare is true")
                );
            }
            if (requestBody.careOutcome() != CareOutcome.ON_TIME
                    && (requestBody.barriers() == null || requestBody.barriers().isEmpty())) {
                return ResponseEntity.badRequest().body(
                        Map.of("error", "At least one barrier is required")
                );
            }
        }

        Optional<SurveyEntity> existing =
                surveyRepository.findByClientSubmissionId(requestBody.clientSubmissionId());
        if (existing.isPresent()) {
            return ResponseEntity.ok(Map.of("submissionRef", existing.get().getSubmissionRef()));
        }

        SurveyEntity survey = new SurveyEntity();
        survey.setSchemaVersion(2);
        survey.setClientSubmissionId(requestBody.clientSubmissionId());
        survey.setLocality(requestBody.locality().trim());
        survey.setNeededCare(requestBody.neededCare());
        survey.setCareOutcome(Boolean.TRUE.equals(requestBody.neededCare())
                ? requestBody.careOutcome() : null);
        survey.setTravelMinutes(requestBody.travelMinutes());
        survey.setTravelTimeBand(requestBody.travelTimeBand());
        survey.setNearbyFacilities(requestBody.nearbyFacilities());
        survey.setSupportPreference(requestBody.supportPreference());
        survey.setKnowsFreeServices(requestBody.knowsFreeServices());
        survey.setBarriers(Boolean.TRUE.equals(requestBody.neededCare())
                ? new HashSet<>(requestBody.barriers() == null
                        ? List.of() : requestBody.barriers())
                : new HashSet<>());
        survey.setFeedback(requestBody.feedback());
        survey.setProblem(Boolean.TRUE.equals(requestBody.neededCare())
                ? "Household healthcare need" : "No household healthcare need");
        survey.setReviewStatus("APPROVED");
        survey.setDemoData(false);

        SurveyEntity saved = surveyRepository.save(survey);
        return ResponseEntity.ok(Map.of("submissionRef", saved.getSubmissionRef()));
    }

    public record SurveyV2Request(
            @NotNull @Pattern(
                    regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$")
            String clientSubmissionId,
            @NotBlank String locality,
            @NotNull Boolean neededCare,
            CareOutcome careOutcome,
            @Size(max = 8) List<Barrier> barriers,
            @Min(0) @Max(600) Integer travelMinutes,
            TravelTimeBand travelTimeBand,
            @Size(max = 6) Set<NearbyFacility> nearbyFacilities,
            SupportPreference supportPreference,
            KnowsFreeServices knowsFreeServices,
            @Size(max = 1000) String feedback,
            String website
    ) {
        @AssertTrue(message =
                "NONE_NEARBY and NOT_SURE must be selected alone in nearbyFacilities")
        public boolean isNearbyFacilitiesSelectionValid() {
            if (nearbyFacilities == null) {
                return true;
            }
            boolean exclusiveSelection = nearbyFacilities.contains(NearbyFacility.NONE_NEARBY)
                    || nearbyFacilities.contains(NearbyFacility.NOT_SURE);
            return !exclusiveSelection || nearbyFacilities.size() == 1;
        }
    }
}
