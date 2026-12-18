package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.CampImpactStatus;
import com.swasthyasetu.backend.CampOutcomeEntity;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.NeedSnapshotEntity;
import com.swasthyasetu.backend.controller.CampImpactResponse;
import com.swasthyasetu.backend.controller.PublicImpactFeedItem;
import com.swasthyasetu.backend.repository.CampOutcomeRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.NeedSnapshotRepository;
import com.swasthyasetu.backend.scoring.NeedScoringProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class ImpactService {

    public static final String CAUTION =
            "Observed changes are associations only and may reflect seasonal trends or other factors, not proof of camp causation.";

    private static final Logger logger = LoggerFactory.getLogger(ImpactService.class);

    private final HealthCampRepository healthCampRepository;
    private final CampOutcomeRepository campOutcomeRepository;
    private final NeedSnapshotRepository needSnapshotRepository;
    private final NeedScoringProperties scoringProperties;

    public ImpactService(
            HealthCampRepository healthCampRepository,
            CampOutcomeRepository campOutcomeRepository,
            NeedSnapshotRepository needSnapshotRepository,
            NeedScoringProperties scoringProperties
    ) {
        this.healthCampRepository = healthCampRepository;
        this.campOutcomeRepository = campOutcomeRepository;
        this.needSnapshotRepository = needSnapshotRepository;
        this.scoringProperties = scoringProperties;
    }

    public CampImpactResponse impactFor(Long campId) {
        HealthCampEntity camp = healthCampRepository.findById(campId)
                .orElseThrow(CampNotFoundException::new);
        CampImpactResponse impact = impactForCamp(camp);
        logger.debug("Calculated impact for camp {} with status {}", campId, impact.impactStatus());
        return impact;
    }

    public List<PublicImpactFeedItem> publicImpactFeed(boolean includeDemo) {
        List<HealthCampEntity> camps = includeDemo
                ? healthCampRepository.findTop20ByStatusOrderByCampDateDescIdDesc(
                        CampStatus.COMPLETED)
                : healthCampRepository.findTop20ByStatusAndDemoDataFalseOrderByCampDateDescIdDesc(
                        CampStatus.COMPLETED);

        return camps.stream()
                .filter(camp -> camp.getStatus() == CampStatus.COMPLETED)
                .filter(camp -> includeDemo || !camp.isDemoData())
                .limit(20)
                .map(camp -> publicFeedItem(camp, impactForCamp(camp)))
                .toList();
    }

    private CampImpactResponse impactForCamp(HealthCampEntity camp) {
        Optional<NeedSnapshotEntity> before = Optional.empty();
        Optional<NeedSnapshotEntity> after = Optional.empty();
        LocalDate followUpDate = camp.getCampDate() == null
                ? null : camp.getCampDate().plusDays(28);

        if (camp.getCampDate() != null && camp.getLocality() != null) {
            before = needSnapshotRepository
                    .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                            camp.getLocality(), camp.isDemoData(), camp.getCampDate());
        }

        Double beforeRate = before.map(this::validSmoothedRate).orElse(null);
        LocalDate beforeDate = before.map(NeedSnapshotEntity::getSnapshotDate).orElse(null);

        if (followUpDate != null && followUpDate.isAfter(LocalDate.now(ZoneOffset.UTC))) {
            return response(
                    camp,
                    outcomeFor(camp),
                    CampImpactStatus.PENDING_FOLLOW_UP,
                    beforeDate,
                    beforeRate,
                    null,
                    null,
                    null
            );
        }

        if (followUpDate != null && camp.getLocality() != null) {
            after = needSnapshotRepository
                    .findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
                            camp.getLocality(), camp.isDemoData(), followUpDate);
        }
        Double afterRate = after.map(this::validSmoothedRate).orElse(null);
        LocalDate afterDate = after.map(NeedSnapshotEntity::getSnapshotDate).orElse(null);

        if (followUpDate == null || beforeRate == null || afterRate == null) {
            return response(
                    camp,
                    outcomeFor(camp),
                    CampImpactStatus.INSUFFICIENT_SNAPSHOTS,
                    beforeDate,
                    beforeRate,
                    afterDate,
                    afterRate,
                    null
            );
        }

        return response(
                camp,
                outcomeFor(camp),
                CampImpactStatus.MEASURED,
                beforeDate,
                beforeRate,
                afterDate,
                afterRate,
                afterRate - beforeRate
        );
    }

    private Double validSmoothedRate(NeedSnapshotEntity snapshot) {
        Double rate = snapshot.getSmoothedRate();
        if (snapshot.getResponseCount() == null
                || snapshot.getResponseCount() < scoringProperties.getMinResponses()
                || rate == null
                || !Double.isFinite(rate)
                || rate < 0.0
                || rate > 1.0) {
            return null;
        }
        return rate;
    }

    private CampOutcomeEntity outcomeFor(HealthCampEntity camp) {
        return camp.getId() == null ? null
                : campOutcomeRepository.findByCampId(camp.getId()).orElse(null);
    }

    private static CampImpactResponse response(
            HealthCampEntity camp,
            CampOutcomeEntity outcome,
            CampImpactStatus impactStatus,
            LocalDate beforeDate,
            Double beforeRate,
            LocalDate afterDate,
            Double afterRate,
            Double delta
    ) {
        return new CampImpactResponse(
                camp.getId(),
                camp.getLocality(),
                camp.getCampType(),
                camp.getCampDate(),
                camp.getStatus(),
                outcome == null ? null : outcome.getAttendees(),
                outcome == null ? null : outcome.getReferrals(),
                impactStatus,
                beforeDate,
                beforeRate,
                afterDate,
                afterRate,
                delta,
                CAUTION
        );
    }

    private static PublicImpactFeedItem publicFeedItem(
            HealthCampEntity camp,
            CampImpactResponse impact
    ) {
        return new PublicImpactFeedItem(
                camp.getId(),
                camp.getTitle(),
                camp.getLocality(),
                camp.getCampType(),
                camp.getCampDate(),
                impact.attendees(),
                impact.referrals(),
                impact.impactStatus(),
                impact.beforeSnapshotDate(),
                impact.beforeRate(),
                impact.afterSnapshotDate(),
                impact.afterRate(),
                impact.delta(),
                impact.caution()
        );
    }

    public static final class CampNotFoundException extends RuntimeException {}
}
