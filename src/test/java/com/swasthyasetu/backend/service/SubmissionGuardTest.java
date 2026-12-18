package com.swasthyasetu.backend.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubmissionGuardTest {

    @Test
    void allowsTwentySubmissionsPerMinute() {
        SubmissionGuard guard = new SubmissionGuard();
        Instant now = Instant.parse("2026-12-17T18:00:00Z");

        for (int i = 0; i < 20; i++) {
            assertTrue(guard.allow("203.0.113.10", now));
        }
        assertFalse(guard.allow("203.0.113.10", now));
    }

    @Test
    void allowsFivePasswordChangesPerMinutePerIp() {
        SubmissionGuard guard = new SubmissionGuard();
        Instant now = Instant.parse("2026-12-17T18:00:00Z");

        for (int i = 0; i < 5; i++) {
            assertTrue(guard.allowPasswordChange("203.0.113.10", now));
        }
        assertFalse(guard.allowPasswordChange("203.0.113.10", now));
        assertTrue(guard.allowPasswordChange("203.0.113.11", now));
    }

    @Test
    void rejectsDuplicateWithinThirtySeconds() {
        SubmissionGuard guard = new SubmissionGuard();
        Instant now = Instant.parse("2026-12-17T18:00:00Z");

        assertFalse(guard.isDuplicate("fingerprint", now));
        assertTrue(guard.isDuplicate("fingerprint", now.plusSeconds(29)));
        assertFalse(guard.isDuplicate("fingerprint", now.plusSeconds(31)));
    }
}
