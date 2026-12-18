package com.swasthyasetu.backend.controller;

import com.swasthyasetu.backend.CampImpactStatus;
import com.swasthyasetu.backend.CampType;

import java.time.LocalDate;

public record PublicImpactFeedItem(
        Long campId,
        String title,
        String locality,
        CampType campType,
        LocalDate campDate,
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
