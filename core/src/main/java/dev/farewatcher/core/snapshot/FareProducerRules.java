package dev.farewatcher.core.snapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Producer-side normalization helpers for snapshot writers (scrapers).
 *
 * <p>Schema v1 requires at most one fare row per {@code departure_date}. When a scrape
 * sees several flights on the same date, emit the <strong>minimum</strong> price.
 */
public final class FareProducerRules {

    private FareProducerRules() {}

    /**
     * Collapse fares so each {@code departure_date} appears once, keeping the minimum price.
     * Row order follows first-seen departure dates. Per-row currency from the min-price row
     * is preserved; if several rows share the same min price, the first such row wins.
     *
     * @param fares raw fare rows (may contain duplicate dates)
     * @return normalized list with one row per departure date
     */
    public static List<FareRow> onePricePerDepartureDate(List<FareRow> fares) {
        Objects.requireNonNull(fares, "fares");
        Map<String, FareRow> byDate = new LinkedHashMap<>();
        for (FareRow fare : fares) {
            Objects.requireNonNull(fare, "fare");
            FareRow existing = byDate.get(fare.departureDate());
            if (existing == null || fare.price() < existing.price()) {
                byDate.put(fare.departureDate(), fare);
            }
        }
        List<FareRow> result = new ArrayList<>(byDate.values());
        result.sort(Comparator.comparing(FareRow::departureDate));
        return List.copyOf(result);
    }
}
