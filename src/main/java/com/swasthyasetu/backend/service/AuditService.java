package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.AuditLogEntity;
import com.swasthyasetu.backend.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void record(
            AuthService.TokenClaims actor,
            String action,
            String targetEntity,
            Object targetId,
            String details
    ) {
        AuditLogEntity log = new AuditLogEntity();
        log.setActorEmail(actor.email());
        log.setActorRole(actor.role());
        log.setAction(action);
        log.setTargetEntity(targetEntity);
        log.setTargetId(targetId == null ? null : targetId.toString());
        log.setDetails(details);
        auditLogRepository.save(log);
    }
}
