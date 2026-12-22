package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.ingest.FareCollectionQuery;
import dev.farewatcher.core.ingest.FareCollectionSummary;

/**
 * {@code GET /v1/collections} — stored fare collections, optional route filter.
 */
final class CollectionsHandler implements HttpHandler {

    private final FareCollectionQuery query;

    CollectionsHandler(FareCollectionQuery query) {
        this.query = query;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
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
            List<FareCollectionSummary> collections = query.list(origin, destination);
            HttpResponses.json(exchange, 200, ApiJson.collectionsResponse(collections));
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
