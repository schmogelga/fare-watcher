package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.ingest.FarePointRepository;

/**
 * {@code DELETE /v1/fares} — delete one route's fare prices, or all fare prices.
 *
 * <p>Both {@code origin} and {@code destination} delete that route. Neither deletes every
 * {@code fare_points} row. One of the two alone is 400. Airports are not deleted.
 */
final class FaresDeleteHandler implements HttpHandler {

    private final FarePointRepository repository;

    FaresDeleteHandler(FarePointRepository repository) {
        this.repository = repository;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"DELETE".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

        Map<String, List<String>> params = FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        String origin = normalizeIata(first(params, "origin"));
        String destination = normalizeIata(first(params, "destination"));

        if ((origin == null) != (destination == null)) {
            HttpResponses.badRequest(
                    exchange, "query parameters 'origin' and 'destination' must be provided together");
            return;
        }

        try {
            int deleted =
                    origin == null
                            ? repository.deleteAll()
                            : repository.deleteRoute(origin, destination);
            HttpResponses.json(exchange, 200, ApiJson.deletedRows(deleted));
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
