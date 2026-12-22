package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

class TrackedCollectSchedulerSlotTest {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final List<LocalTime> DEFAULTS =
            List.of(LocalTime.of(10, 0), LocalTime.of(16, 0));

    @Test
    void nextSlotIsTenThenSixteenSaoPaulo() {
        Instant beforeMorning = saoPaulo(2026, 12, 22, 9, 59, 0);
        Instant morning = saoPaulo(2026, 12, 22, 10, 0, 0);
        Instant midday = saoPaulo(2026, 12, 22, 12, 0, 0);
        Instant afternoon = saoPaulo(2026, 12, 22, 16, 0, 0);
        Instant evening = saoPaulo(2026, 12, 22, 16, 0, 1);

        assertEquals(morning, TrackedCollectScheduler.nextSlotStrictlyAfter(beforeMorning, DEFAULTS));
        assertEquals(afternoon, TrackedCollectScheduler.nextSlotStrictlyAfter(morning, DEFAULTS));
        assertEquals(afternoon, TrackedCollectScheduler.nextSlotStrictlyAfter(midday, DEFAULTS));
        assertEquals(
                saoPaulo(2026, 12, 23, 10, 0, 0),
                TrackedCollectScheduler.nextSlotStrictlyAfter(afternoon, DEFAULTS));
        assertEquals(
                saoPaulo(2026, 12, 23, 10, 0, 0),
                TrackedCollectScheduler.nextSlotStrictlyAfter(evening, DEFAULTS));
    }

    @Test
    void nextSlotUsesSavedTimesInClockOrder() {
        List<LocalTime> custom = List.of(LocalTime.of(8, 15), LocalTime.of(12, 30), LocalTime.of(21, 0));
        assertEquals(
                saoPaulo(2026, 12, 22, 8, 15, 0),
                TrackedCollectScheduler.nextSlotStrictlyAfter(saoPaulo(2026, 12, 22, 8, 0, 0), custom));
        assertEquals(
                saoPaulo(2026, 12, 22, 12, 30, 0),
                TrackedCollectScheduler.nextSlotStrictlyAfter(saoPaulo(2026, 12, 22, 8, 15, 0), custom));
        assertEquals(
                saoPaulo(2026, 12, 23, 8, 15, 0),
                TrackedCollectScheduler.nextSlotStrictlyAfter(saoPaulo(2026, 12, 22, 21, 0, 0), custom));
    }

    @Test
    void exactSlotMatchesSavedTimesOnTheSecond() {
        assertTrue(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 10, 0, 0), DEFAULTS));
        assertTrue(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 16, 0, 0), DEFAULTS));
        assertFalse(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 10, 0, 1), DEFAULTS));
        assertFalse(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 9, 59, 59), DEFAULTS));
        List<LocalTime> custom = List.of(LocalTime.of(12, 30));
        assertTrue(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 12, 30, 0), custom));
        assertFalse(TrackedCollectScheduler.isExactSlot(saoPaulo(2026, 12, 22, 10, 0, 0), custom));
    }

    private static Instant saoPaulo(
            int year, int month, int day, int hour, int minute, int second) {
        return LocalDateTime.of(year, month, day, hour, minute, second).atZone(ZONE).toInstant();
    }
}
