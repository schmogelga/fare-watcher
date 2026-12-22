package dev.farewatcher.core.http;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.farewatcher.core.db.CollectRunRepository;
import dev.farewatcher.core.db.CollectTimeRepository;
import dev.farewatcher.core.db.CollectTimes;
import dev.farewatcher.core.db.TrackedRoute;
import dev.farewatcher.core.db.TrackedRouteRepository;

/**
 * While {@code serve} is running, Collects each registered route at that route's saved
 * Collect times in America/Sao_Paulo. Routes that share a time run sequentially in
 * registration order through {@link CollectService}. A slot that passed while serve was
 * down is skipped.
 */
final class TrackedCollectScheduler implements AutoCloseable {

    private final CollectService collectService;
    private final TrackedRouteRepository trackedRoutes;
    private final CollectTimeRepository collectTimes;
    private final Object ingestLock;
    private final ScheduleClock clock;
    private final Thread thread;
    private volatile boolean closed;

    TrackedCollectScheduler(
            CollectService collectService,
            TrackedRouteRepository trackedRoutes,
            CollectTimeRepository collectTimes,
            Object ingestLock,
            ScheduleClock clock) {
        this.collectService = Objects.requireNonNull(collectService, "collectService");
        this.trackedRoutes = Objects.requireNonNull(trackedRoutes, "trackedRoutes");
        this.collectTimes = Objects.requireNonNull(collectTimes, "collectTimes");
        this.ingestLock = Objects.requireNonNull(ingestLock, "ingestLock");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.thread = new Thread(this::loop, "tracked-collect-schedule");
        this.thread.setDaemon(true);
    }

    void start() {
        thread.start();
    }

    void timesChanged() {
        thread.interrupt();
    }

    @Override
    public void close() {
        closed = true;
        thread.interrupt();
        try {
            thread.join(5_000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static boolean isExactSlot(Instant instant, List<LocalTime> slots) {
        LocalTime time = instant.atZone(CollectTimes.ZONE).toLocalTime();
        for (LocalTime slot : slots) {
            if (time.equals(slot)) {
                return true;
            }
        }
        return false;
    }

    static Instant nextSlotStrictlyAfter(Instant instant, List<LocalTime> slots) {
        if (slots.isEmpty()) {
            throw new IllegalArgumentException("at least one collect time is required");
        }
        ZonedDateTime local = instant.atZone(CollectTimes.ZONE);
        LocalTime now = local.toLocalTime();
        for (LocalTime slot : slots) {
            if (now.isBefore(slot)) {
                return local.toLocalDate().atTime(slot).atZone(CollectTimes.ZONE).toInstant();
            }
        }
        return local.toLocalDate()
                .plusDays(1)
                .atTime(slots.get(0))
                .atZone(CollectTimes.ZONE)
                .toInstant();
    }

    static List<LocalTime> parseSlots(List<String> times) {
        List<LocalTime> slots = new ArrayList<>();
        for (String time : times) {
            slots.add(CollectTimes.parse(time));
        }
        slots.sort(LocalTime::compareTo);
        return List.copyOf(slots);
    }

    private void loop() {
        Instant lastCollected = null;
        Instant startedAt = clock.instant();
        Instant after = startedAt;
        List<LocalTime> startedSlots = loadSlots();
        if (!startedSlots.isEmpty() && isExactSlot(startedAt, startedSlots)) {
            collectRoutesAt(CollectTimes.format(startedAt.atZone(CollectTimes.ZONE).toLocalTime()));
            lastCollected = startedAt;
        }
        while (!closed) {
            List<LocalTime> slots = loadSlots();
            Instant next = slots.isEmpty() ? after.plusSeconds(1) : nextSlotStrictlyAfter(after, slots);
            try {
                clock.await(next);
            } catch (InterruptedException e) {
                if (closed) {
                    Thread.currentThread().interrupt();
                    return;
                }
                Thread.interrupted();
                continue;
            }
            if (closed) {
                return;
            }
            Instant now = clock.instant();
            slots = loadSlots();
            if (slots.isEmpty()) {
                after = now;
                continue;
            }
            LocalTime nextTime = next.atZone(CollectTimes.ZONE).toLocalTime();
            if (!now.isBefore(next)
                    && slots.contains(nextTime)
                    && (lastCollected == null || next.isAfter(lastCollected))) {
                collectRoutesAt(CollectTimes.format(nextTime));
                lastCollected = next;
                after = next;
            }
        }
    }

    private List<LocalTime> loadSlots() {
        synchronized (ingestLock) {
            try {
                return parseSlots(collectTimes.listDistinctTimes());
            } catch (SQLException e) {
                return List.of();
            }
        }
    }

    private void collectRoutesAt(String hhmm) {
        List<TrackedRoute> routes;
        Set<Long> due;
        synchronized (ingestLock) {
            try {
                routes = trackedRoutes.list();
                due = collectTimes.routeIdsWithTime(hhmm);
            } catch (SQLException e) {
                return;
            }
        }
        for (TrackedRoute route : routes) {
            if (closed) {
                return;
            }
            if (!due.contains(route.id())) {
                continue;
            }
            try {
                synchronized (ingestLock) {
                    if (trackedRoutes.find(route.id()).isEmpty()) {
                        continue;
                    }
                    if (!collectTimes.list(route.id()).contains(hhmm)) {
                        continue;
                    }
                }
                collectService.collect(
                        route.origin(),
                        route.destination(),
                        route.fromDate(),
                        route.toDate(),
                        CollectRunRepository.TRIGGER_SCHEDULED);
            } catch (SQLException e) {
                // Skip this route if the registration cannot be re-read. Later routes still run.
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ignored) {
                // CollectService already persisted the failed run. Later routes still run.
            }
        }
    }
}
