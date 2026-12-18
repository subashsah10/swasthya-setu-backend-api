package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.CampOutcomeEntity;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.controller.CampOutcomeRequest;
import com.swasthyasetu.backend.controller.CampOutcomeResponse;
import com.swasthyasetu.backend.repository.CampOutcomeRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
@Transactional
public class CampOutcomeService {

    private static final Logger log = LoggerFactory.getLogger(CampOutcomeService.class);

    private final CampOutcomeRepository campOutcomeRepository;
    private final HealthCampRepository healthCampRepository;
    private final AuditService auditService;

    public CampOutcomeService(
            CampOutcomeRepository campOutcomeRepository,
            HealthCampRepository healthCampRepository,
            AuditService auditService
    ) {
        this.campOutcomeRepository = campOutcomeRepository;
        this.healthCampRepository = healthCampRepository;
        this.auditService = auditService;
    }

    public CampOutcomeResponse reportOutcome(
            Long campId,
            CampOutcomeRequest request,
            AuthService.TokenClaims actor
    ) {
        HealthCampEntity camp = healthCampRepository.findById(campId)
                .orElseThrow(CampNotFoundException::new);
        if (campOutcomeRepository.existsByCampId(campId)) {
            throw new CampOutcomeAlreadyExistsException();
        }

        CampOutcomeEntity outcome = new CampOutcomeEntity();
        outcome.setCampId(campId);
        outcome.setAttendees(request.attendees());
        outcome.setReferrals(request.referrals() == null ? 0 : request.referrals());
        outcome.setServicesDelivered(request.servicesDelivered());
        outcome.setNotes(request.notes());
        outcome.setReportedBy(actor.email());
        outcome.setReportedAt(Instant.now());
        CampOutcomeEntity saved = campOutcomeRepository.saveAndFlush(outcome);

        camp.setStatus(CampStatus.COMPLETED);
        healthCampRepository.save(camp);
        auditService.record(
                actor,
                "REPORT_OUTCOME",
                "HealthCamp",
                campId,
                "Camp outcome reported"
        );
        log.info("Recorded outcome for camp {} by {}", campId, actor.email());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Optional<CampOutcomeResponse> outcomeForCamp(Long campId) {
        return campOutcomeRepository.findByCampId(campId).map(CampOutcomeService::toResponse);
    }

    @Transactional(readOnly = true)
    public boolean hasOutcomeForCamp(Long campId) {
        return campOutcomeRepository.existsByCampId(campId);
    }

    private static CampOutcomeResponse toResponse(CampOutcomeEntity outcome) {
        return new CampOutcomeResponse(
                outcome.getId(),
                outcome.getCampId(),
                outcome.getAttendees(),
                outcome.getReferrals(),
                outcome.getServicesDelivered(),
                outcome.getNotes(),
                outcome.getReportedBy(),
                outcome.getReportedAt()
        );
    }

    public static final class CampNotFoundException extends RuntimeException {}

    public static final class CampOutcomeAlreadyExistsException extends RuntimeException {}
}
