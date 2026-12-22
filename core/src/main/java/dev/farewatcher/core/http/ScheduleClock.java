package dev.farewatcher.core.http;

import java.time.Instant;

/**
 * Clock used by the serve Collect schedule. Tests inject a stepped clock so CI does not
 * wait until 10:00 or 16:00 America/Sao_Paulo.
 */
interface ScheduleClock {

    Instant instant();

    void await(Instant target) throws InterruptedException;
}
