package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.aggregate.FareAggregator;

/**
 * {@code GET /v1/fares/departures} — distinct stored departure dates for a route.
 */
final class FareDeparturesHandler implements HttpHandler {

    private final FareAggregator aggregator;

    FareDeparturesHandler(FareAggregator aggregator) {
        this.aggregator = aggregator;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

        Map<String, List<String>> query = FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        String origin = normalizeIata(first(query, "origin"));
        String destination = normalizeIata(first(query, "destination"));

        if (origin == null) {
            HttpResponses.badRequest(exchange, "query parameter 'origin' is required");
            return;
        }
        if (destination == null) {
            HttpResponses.badRequest(exchange, "query parameter 'destination' is required");
            return;
        }

        try {
            List<String> dates = aggregator.storedDepartureDates(origin, destination);
            HttpResponses.json(exchange, 200, ApiJson.departuresResponse(origin, destination, dates));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private static String normalizeIata(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private static String first(Map<String, List<String>> query, String key) {
        List<String> values = query.get(key);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }
}
