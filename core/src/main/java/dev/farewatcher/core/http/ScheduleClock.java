package dev.farewatcher.core.http;

import java.time.Instant;

/**
 * Clock used by the serve Collect schedule. Tests inject a stepped clock so CI does not
 * wait until a saved America/Sao_Paulo Collect time. {@link #await} may return before the
 * target so the scheduler can re-read saved times.
 */
interface ScheduleClock {

    Instant instant();

    void await(Instant target) throws InterruptedException;
}
