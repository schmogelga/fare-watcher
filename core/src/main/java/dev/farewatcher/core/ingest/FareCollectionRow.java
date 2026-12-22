package dev.farewatcher.core.ingest;

/**
 * One stored fare point inside a collection (R2).
 */
public record FareCollectionRow(String departureDate, double price, String currency) {}
