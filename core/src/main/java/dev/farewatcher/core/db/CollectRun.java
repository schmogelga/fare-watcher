package dev.farewatcher.core.db;

/**
 * One Collect attempt: route and window, timing, success or failure, and the scraper log
 * copied from that run. Incoming-folder imports are not Collect runs.
 */
public record CollectRun(
        long id,
        String origin,
        String destination,
        String fromDate,
        String toDate,
        String trigger,
        String status,
        String startedAt,
        String finishedAt,
        String collectedAt,
        String error,
        String scraperLog) {}
