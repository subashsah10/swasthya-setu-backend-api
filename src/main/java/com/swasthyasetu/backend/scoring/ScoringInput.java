package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;

import java.time.Instant;
import java.util.Set;

public record ScoringInput(
        Instant createdAt,
        CareOutcome careOutcome,
        Set<Barrier> barriers,
        Integer travelMinutes
) {}
