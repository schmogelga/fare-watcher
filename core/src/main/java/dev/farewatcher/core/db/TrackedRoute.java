package dev.farewatcher.core.db;

/**
 * One registered tracked route: origin, destination, and the inclusive departure window
 * stored at registration. The window stays on those calendar dates.
 */
public record TrackedRoute(
        long id, String origin, String destination, String fromDate, String toDate, String createdAt) {}
