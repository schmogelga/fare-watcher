package dev.farewatcher.core.http;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.aggregate.BestBuyMoment;
import dev.farewatcher.core.aggregate.CheapestDeparture;
import dev.farewatcher.core.aggregate.DailyMinPoint;
import dev.farewatcher.core.aggregate.FareAggregator;

/**
 * {@code GET /v1/fares/history} — min-per-day series plus cheapest departure and best-buy moments.
 */
final class FareHistoryHandler implements HttpHandler {

    private final FareAggregator aggregator;

    FareHistoryHandler(FareAggregator aggregator) {
        this.aggregator = aggregator;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

        Map<String, List<String>> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String origin = first(query, "origin");
        String destination = first(query, "destination");
        List<String> departureDates = query.getOrDefault("departure_date", List.of());

        if (origin == null || origin.isBlank()) {
            HttpResponses.badRequest(exchange, "query parameter 'origin' is required");
            return;
        }
        if (destination == null || destination.isBlank()) {
            HttpResponses.badRequest(exchange, "query parameter 'destination' is required");
            return;
        }
        if (departureDates.isEmpty()) {
            HttpResponses.badRequest(
                    exchange, "at least one query parameter 'departure_date' is required");
            return;
        }

        // Preserve order, drop blanks / duplicates
        Set<String> uniqueDates = new LinkedHashSet<>();
        for (String date : departureDates) {
            if (date != null && !date.isBlank()) {
                uniqueDates.add(date.trim());
            }
        }
        if (uniqueDates.isEmpty()) {
            HttpResponses.badRequest(
                    exchange, "at least one non-empty 'departure_date' is required");
            return;
        }
        List<String> dates = List.copyOf(uniqueDates);

        try {
            List<DailyMinPoint> series =
                    aggregator.minPricePerCalendarDay(origin, destination, dates);
            Optional<CheapestDeparture> cheapest =
                    aggregator.cheapestDeparture(origin, destination, dates);
            List<BestBuyMoment> bestBuys = new ArrayList<>();
            for (String date : dates) {
                aggregator.bestBuyMoment(origin, destination, date).ifPresent(bestBuys::add);
            }
            HttpResponses.json(
                    exchange,
                    200,
                    ApiJson.historyResponse(origin, destination, dates, series, cheapest, bestBuys));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    static Map<String, List<String>> parseQuery(String rawQuery) {
        Map<String, List<String>> result = new java.util.LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String rawKey = eq >= 0 ? pair.substring(0, eq) : pair;
            String rawValue = eq >= 0 ? pair.substring(eq + 1) : "";
            String key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
            String value = URLDecoder.decode(rawValue, StandardCharsets.UTF_8);
            result.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
        }
        return result;
    }

    private static String first(Map<String, List<String>> query, String key) {
        List<String> values = query.get(key);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }
}
