package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.CampImpactStatus;
import com.swasthyasetu.backend.CampStatus;
import com.swasthyasetu.backend.CampType;

import java.time.LocalDate;

public record CampImpactResponse(
        Long campId,
        String locality,
        CampType campType,
        LocalDate campDate,
        CampStatus status,
        Integer attendees,
        Integer referrals,
        CampImpactStatus impactStatus,
        LocalDate beforeSnapshotDate,
        Double beforeRate,
        LocalDate afterSnapshotDate,
        Double afterRate,
        Double delta,
        String caution
) {}
