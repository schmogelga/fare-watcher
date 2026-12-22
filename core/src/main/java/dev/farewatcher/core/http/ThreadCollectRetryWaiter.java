package dev.farewatcher.core.http;

import java.time.Duration;
import java.util.Objects;

/** Real wait used by production {@code serve}. */
final class ThreadCollectRetryWaiter implements CollectRetryWaiter {

    static final ThreadCollectRetryWaiter INSTANCE = new ThreadCollectRetryWaiter();

    private ThreadCollectRetryWaiter() {}

    @Override
    public void await(Duration duration) throws InterruptedException {
        Objects.requireNonNull(duration, "duration");
        long millis = duration.toMillis();
        if (millis > 0) {
            Thread.sleep(millis);
        }
    }
}
