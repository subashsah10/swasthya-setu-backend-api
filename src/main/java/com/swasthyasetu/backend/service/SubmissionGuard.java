package com.swasthyasetu.backend.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SubmissionGuard {

    private static final int MAX_SUBMISSIONS_PER_MINUTE = 20;
    private static final int MAX_PASSWORD_CHANGES_PER_MINUTE = 5;
    private static final long DUPLICATE_WINDOW_SECONDS = 30;

    private final Map<String, ArrayDeque<Instant>> submissionsByIp =
            new ConcurrentHashMap<>();
    private final Map<String, ArrayDeque<Instant>> passwordChangesByIp =
            new ConcurrentHashMap<>();
    private final Map<String, Instant> recentSubmissions =
            new ConcurrentHashMap<>();

    public boolean allow(String ipAddress, Instant now) {
        return allow(submissionsByIp, ipAddress, now, MAX_SUBMISSIONS_PER_MINUTE);
    }

    public boolean allowPasswordChange(String ipAddress, Instant now) {
        return allow(passwordChangesByIp, ipAddress, now, MAX_PASSWORD_CHANGES_PER_MINUTE);
    }

    private boolean allow(
            Map<String, ArrayDeque<Instant>> requestsByIp,
            String ipAddress,
            Instant now,
            int limit
    ) {
        String key = ipAddress == null || ipAddress.isBlank() ? "unknown" : ipAddress;
        synchronized (requestsByIp) {
            Instant cutoff = now.minusSeconds(60);
            requestsByIp.entrySet().removeIf(entry -> {
                ArrayDeque<Instant> requests = entry.getValue();
                synchronized (requests) {
                    requests.removeIf(timestamp -> timestamp.isBefore(cutoff));
                    return requests.isEmpty();
                }
            });
            ArrayDeque<Instant> requests = requestsByIp.computeIfAbsent(
                    key,
                    ignored -> new ArrayDeque<>()
            );
            synchronized (requests) {
                while (!requests.isEmpty() && requests.peekFirst().isBefore(cutoff)) {
                    requests.removeFirst();
                }
                if (requests.size() >= limit) {
                    return false;
                }
                requests.addLast(now);
                return true;
            }
        }
    }

    public boolean isDuplicate(String fingerprint, Instant now) {
        synchronized (recentSubmissions) {
            recentSubmissions.entrySet().removeIf(entry ->
                    entry.getValue().isBefore(now.minusSeconds(DUPLICATE_WINDOW_SECONDS))
            );
            Instant previous = recentSubmissions.get(fingerprint);
            if (previous != null
                    && previous.isAfter(now.minusSeconds(DUPLICATE_WINDOW_SECONDS))) {
                return true;
            }
            recentSubmissions.put(fingerprint, now);
            return false;
        }
    }
}
