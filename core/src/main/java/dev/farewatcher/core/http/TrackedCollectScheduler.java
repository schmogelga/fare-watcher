package dev.farewatcher.core.http;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;

import dev.farewatcher.core.db.CollectRunRepository;
import dev.farewatcher.core.db.TrackedRoute;
import dev.farewatcher.core.db.TrackedRouteRepository;

/**
 * While {@code serve} is running, Collects every registered route at 10:00 and 16:00
 * America/Sao_Paulo. Routes run sequentially in registration order through
 * {@link CollectService}. A slot that passed while serve was down is skipped.
 */
final class TrackedCollectScheduler implements AutoCloseable {

    static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    static final LocalTime MORNING = LocalTime.of(10, 0);
    static final LocalTime AFTERNOON = LocalTime.of(16, 0);

    private final CollectService collectService;
    private final TrackedRouteRepository trackedRoutes;
    private final Object ingestLock;
    private final ScheduleClock clock;
    private final Thread thread;
    private volatile boolean closed;

    TrackedCollectScheduler(
            CollectService collectService,
            TrackedRouteRepository trackedRoutes,
            Object ingestLock,
            ScheduleClock clock) {
        this.collectService = Objects.requireNonNull(collectService, "collectService");
        this.trackedRoutes = Objects.requireNonNull(trackedRoutes, "trackedRoutes");
        this.ingestLock = Objects.requireNonNull(ingestLock, "ingestLock");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.thread = new Thread(this::loop, "tracked-collect-schedule");
        this.thread.setDaemon(true);
    }

    void start() {
        thread.start();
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

    static boolean isExactSlot(Instant instant) {
        ZonedDateTime local = instant.atZone(ZONE);
        LocalTime time = local.toLocalTime();
        return time.equals(MORNING) || time.equals(AFTERNOON);
    }

    static Instant slotInstant(Instant instant) {
        ZonedDateTime local = instant.atZone(ZONE);
        LocalTime slot = local.toLocalTime().getHour() < 16 ? MORNING : AFTERNOON;
        return local.toLocalDate().atTime(slot).atZone(ZONE).toInstant();
    }

    static Instant nextSlotStrictlyAfter(Instant instant) {
        ZonedDateTime local = instant.atZone(ZONE);
        ZonedDateTime morning = local.toLocalDate().atTime(MORNING).atZone(ZONE);
        ZonedDateTime afternoon = local.toLocalDate().atTime(AFTERNOON).atZone(ZONE);
        if (local.isBefore(morning)) {
            return morning.toInstant();
        }
        if (local.isBefore(afternoon)) {
            return afternoon.toInstant();
        }
        return local.toLocalDate().plusDays(1).atTime(MORNING).atZone(ZONE).toInstant();
    }

    private void loop() {
        try {
            Instant startedAt = clock.instant();
            if (isExactSlot(startedAt)) {
                collectRegisteredRoutes();
            }
            Instant next = nextSlotStrictlyAfter(clock.instant());
            while (!closed) {
                clock.await(next);
                if (closed) {
                    return;
                }
                collectRegisteredRoutes();
                next = nextSlotStrictlyAfter(clock.instant());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void collectRegisteredRoutes() {
        List<TrackedRoute> routes;
        synchronized (ingestLock) {
            try {
                routes = trackedRoutes.list();
            } catch (SQLException e) {
                return;
            }
        }
        for (TrackedRoute route : routes) {
            if (closed) {
                return;
            }
            try {
                synchronized (ingestLock) {
                    if (trackedRoutes.find(route.id()).isEmpty()) {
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
