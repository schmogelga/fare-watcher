package dev.farewatcher.core.http;

import java.time.Instant;

/** Stepped clock for schedule tests. Advancing time unblocks {@link #await}. */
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
            while (now.isBefore(target)) {
                wait();
            }
        }
    }
}
