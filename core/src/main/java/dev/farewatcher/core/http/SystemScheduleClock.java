package dev.farewatcher.core.http;

import java.time.Duration;
import java.time.Instant;

/**
 * Wall clock and interruptible sleep for the production serve schedule. {@link #await}
 * returns when the target is reached or after at most one second, so the scheduler can
 * re-read saved Collect times.
 */
final class SystemScheduleClock implements ScheduleClock {

    static SystemScheduleClock system() {
        return new SystemScheduleClock();
    }

    @Override
    public Instant instant() {
        return Instant.now();
    }

    @Override
    public void await(Instant target) throws InterruptedException {
        Instant now = instant();
        if (!now.isBefore(target)) {
            return;
        }
        long millis = Duration.between(now, target).toMillis();
        Thread.sleep(Math.min(Math.max(millis, 1L), 1_000L));
    }
}
