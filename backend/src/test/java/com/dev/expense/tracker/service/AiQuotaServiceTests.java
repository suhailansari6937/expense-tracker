package com.dev.expense.tracker.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiQuotaServiceTests {
    private final Clock clock = mock(Clock.class);
    private final Instant start = Instant.parse("2026-07-11T18:28:59Z");

    @Test
    void rollingMinuteSurvivesIndianMidnightAndDailyLimitsReset() {
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Kolkata"));
        when(clock.instant()).thenReturn(start);
        var quota = new AiQuotaService(1, 2, 3, clock);
        quota.reserve("a");
        blocked(quota, "a");
        quota.reserve("b");
        when(clock.instant()).thenReturn(start.plusSeconds(60));
        quota.reserve("a");
        blocked(quota, "c");
        when(clock.instant()).thenReturn(start.plusSeconds(61));
        blocked(quota, "a");
        quota.reserve("c");
        when(clock.instant()).thenReturn(start.plusSeconds(120));
        quota.reserve("a");
    }

    @Test
    void simultaneousRequestsCannotOverspendUserBudget() {
        var quota = new AiQuotaService(100, 3, 100);
        long allowed = IntStream.range(0, 40).parallel().filter(i -> {
            try {
                quota.reserve("a");
                return true;
            } catch (ResponseStatusException limit) {
                assertEquals(429, limit.getStatusCode().value());
                return false;
            }
        }).count();
        assertEquals(3, allowed);
        quota.reserve("b");
    }

    private void blocked(AiQuotaService quota, String user) {
        assertEquals(429, assertThrows(ResponseStatusException.class,
                () -> quota.reserve(user)).getStatusCode().value());
    }
}
