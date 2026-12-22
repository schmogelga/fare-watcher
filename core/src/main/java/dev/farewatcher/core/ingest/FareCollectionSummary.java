package dev.farewatcher.core.ingest;

import java.util.List;

/**
 * One stored collection: fare points that share a snapshot identity
 * ({@code source}, {@code origin}, {@code destination}, {@code trip_type}, {@code collected_at}).
 */
public record FareCollectionSummary(
        String origin,
        String destination,
        String collectedAt,
        String source,
        String tripType,
        int priceCount,
        List<String> departureDates) {

    public FareCollectionSummary {
        departureDates = List.copyOf(departureDates);
    }
}
