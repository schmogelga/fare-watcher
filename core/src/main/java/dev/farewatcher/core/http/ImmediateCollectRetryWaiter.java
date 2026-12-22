package dev.farewatcher.core.http;

import java.time.Duration;
import java.util.Objects;

/**
 * Test waiter: records nothing and returns at once so CI does not sleep the Collect
 * retry intervals.
 */
final class ImmediateCollectRetryWaiter implements CollectRetryWaiter {

    static final ImmediateCollectRetryWaiter INSTANCE = new ImmediateCollectRetryWaiter();

    private ImmediateCollectRetryWaiter() {}

    @Override
    public void await(Duration duration) throws InterruptedException {
        Objects.requireNonNull(duration, "duration");
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("collect retry wait interrupted");
        }
    }
}
