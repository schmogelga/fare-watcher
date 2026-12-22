package dev.farewatcher.core.http;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Records Collect retry waits and returns at once so tests never sleep the real
 * 20-second and 60-second intervals.
 */
final class RecordingCollectRetryWaiter implements CollectRetryWaiter {

    private final List<Duration> waits = new ArrayList<>();

    @Override
    public synchronized void await(Duration duration) throws InterruptedException {
        Objects.requireNonNull(duration, "duration");
        waits.add(duration);
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("collect retry wait interrupted");
        }
    }

    synchronized List<Duration> waits() {
        return List.copyOf(waits);
    }
}
