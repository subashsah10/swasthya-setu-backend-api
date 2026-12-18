package com.swasthyasetu.backend.controller;

import java.time.Instant;

public record CampOutcomeResponse(
        Long id,
        Long campId,
        Integer attendees,
        Integer referrals,
        String servicesDelivered,
        String notes,
        String reportedBy,
        Instant reportedAt
) {}
