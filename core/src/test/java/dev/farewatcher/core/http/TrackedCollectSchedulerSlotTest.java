package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

class TrackedCollectSchedulerSlotTest {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    @Test
    void nextSlotIsTenThenSixteenSaoPaulo() {
        Instant beforeMorning = saoPaulo(2026, 12, 22, 9, 59, 0);
        Instant morning = saoPaulo(2026, 12, 22, 10, 0, 0);
        Instant midday = saoPaulo(2026, 12, 22, 12, 0, 0);
        Instant afternoon = saoPaulo(2026, 12, 22, 16, 0, 0);
        Instant evening = saoPaulo(2026, 12, 22, 16, 0, 1);

        assertEquals(morning, TrackedCollectScheduler.nextSlotStrictlyAfter(beforeMorning));
        assertEquals(afternoon, TrackedCollectScheduler.nextSlotStrictlyAfter(morning));
        assertEquals(afternoon, TrackedCollectScheduler.nextSlotStrictlyAfter(midday));
        assertEquals(
                saoPaulo(2026, 12, 23, 10, 0, 0),
                TrackedCollectScheduler.nextSlotStrictlyAfter(afternoon));
        assertEquals(
                saoPaulo(2026, 12, 23, 10, 0, 0),
                TrackedCollectScheduler.nextSlotStrictlyAfter(evening));
    }

    @Test
    void exactSlotIsTenOrSixteenOnTheSecond() {
        assertTrue(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 10, 0, 0)));
        assertTrue(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 16, 0, 0)));
        assertFalse(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 10, 0, 1)));
        assertFalse(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 9, 59, 59)));
    }

    private static Instant saoPaulo(
            int year, int month, int day, int hour, int minute, int second) {
        return LocalDateTime.of(year, month, day, hour, minute, second).atZone(ZONE).toInstant();
    }
}
