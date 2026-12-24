package com.dev.expense.tracker.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Single-instance limits. Count attempts before dispatch, including failed calls. */
@Service
public class AiQuotaService {
    private final Clock clock;
    private final int perMinute;
    private final int perUser;
    private final int total;
    private final Map<String, Usage> users = new HashMap<>();
    private LocalDate day;
    private int used;
    private Instant blockedUntil = Instant.MIN;

    private static class Usage {
        int daily;
        final ArrayDeque<Instant> recent = new ArrayDeque<>();
    }

    @Autowired
    public AiQuotaService(@Value("${app.ai.requests-per-minute}") int perMinute,
                          @Value("${app.ai.daily-user-limit}") int perUser,
                          @Value("${app.ai.daily-global-limit}") int total) {
        this(perMinute, perUser, total, Clock.system(ZoneId.of("Asia/Kolkata")));
    }

    AiQuotaService(int perMinute, int perUser, int total, Clock clock) {
        this.clock = clock;
        this.perMinute = perMinute;
        this.perUser = perUser;
        this.total = total;
    }

    synchronized void reserve(String principal) {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, clock.getZone());
        if (!today.equals(day)) {
            day = today;
            used = 0;
            users.values().removeIf(u -> u.recent.isEmpty() || !u.recent.getLast().isAfter(now.minusSeconds(60)));
            users.values().forEach(u -> u.daily = 0);
        }
        if (now.isBefore(blockedUntil) || used >= total || perMinute <= 0 || perUser <= 0) {
            throw exhausted();
        }
        Usage usage = users.computeIfAbsent(principal, ignored -> new Usage());
        while (!usage.recent.isEmpty() && !usage.recent.getFirst().isAfter(now.minusSeconds(60))) {
            usage.recent.removeFirst();
        }
        if (usage.daily >= perUser || usage.recent.size() >= perMinute) throw exhausted();
        usage.recent.addLast(now);
        usage.daily++;
        used++;
    }

    synchronized ResponseStatusException providerExhausted() {
        blockedUntil = clock.instant().plusSeconds(60);
        return exhausted();
    }

    private ResponseStatusException exhausted() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "AI limit reached. Use manual entry or try later.");
    }
}
