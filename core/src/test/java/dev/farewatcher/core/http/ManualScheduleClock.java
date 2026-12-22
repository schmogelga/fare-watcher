package dev.farewatcher.core.http;

import java.time.Instant;

/**
 * Stepped clock for schedule tests. Advancing time unblocks {@link #await}. A short wait
 * timeout also returns so the scheduler can re-read saved Collect times.
 */
final class ManualScheduleClock implements ScheduleClock {

    private Instant now;

    ManualScheduleClock(Instant now) {
        this.now = now;
    }

    @Override
    public synchronized Instant instant() {
        return now;
    }

    synchronized void set(Instant next) {
        this.now = next;
        notifyAll();
    }

    @Override
    public void await(Instant target) throws InterruptedException {
        synchronized (this) {
            if (now.isBefore(target)) {
                wait(50L);
            }
        }
    }
}
