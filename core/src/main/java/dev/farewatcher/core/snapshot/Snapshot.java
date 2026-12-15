package dev.farewatcher.core.snapshot;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Validated schema-v1 snapshot ready for persistence.
 */
public final class Snapshot {

    private final String schemaVersion;
    private final Instant collectedAt;
    private final String origin;
    private final String destination;
    private final String tripType;
    private final String source;
    private final String currency;
    private final List<FareRow> fares;

    public Snapshot(
            String schemaVersion,
            Instant collectedAt,
            String origin,
            String destination,
            String tripType,
            String source,
            String currency,
            List<FareRow> fares) {
        this.schemaVersion = Objects.requireNonNull(schemaVersion, "schemaVersion");
        this.collectedAt = Objects.requireNonNull(collectedAt, "collectedAt");
        this.origin = Objects.requireNonNull(origin, "origin");
        this.destination = Objects.requireNonNull(destination, "destination");
        this.tripType = Objects.requireNonNull(tripType, "tripType");
        this.source = Objects.requireNonNull(source, "source");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.fares = List.copyOf(Objects.requireNonNull(fares, "fares"));
    }

    public String schemaVersion() {
        return schemaVersion;
    }

    public Instant collectedAt() {
        return collectedAt;
    }

    public String origin() {
        return origin;
    }

    public String destination() {
        return destination;
    }

    public String tripType() {
        return tripType;
    }

    public String source() {
        return source;
    }

    public String currency() {
        return currency;
    }

    public List<FareRow> fares() {
        return fares;
    }
}
