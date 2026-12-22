package dev.farewatcher.core.http;

import java.time.Duration;

/**
 * Wait between failed Collect attempts. Production {@code serve} sleeps for the real
 * duration. Tests inject a waiter that records the requested waits and returns at once.
 */
interface CollectRetryWaiter {

    void await(Duration duration) throws InterruptedException;
}
