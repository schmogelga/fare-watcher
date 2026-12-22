package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.ingest.FareCollectionQuery;
import dev.farewatcher.core.ingest.FareCollectionRow;

/**
 * {@code GET /v1/collections/rows} — fare points for one snapshot identity.
 *
 * <p>Unknown identity returns 200 with an empty {@code rows} list.
 */
final class CollectionRowsHandler implements HttpHandler {

    private final FareCollectionQuery query;

    CollectionRowsHandler(FareCollectionQuery query) {
        this.query = query;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

        Map<String, List<String>> params = FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        String source = required(first(params, "source"));
        String origin = normalizeIata(first(params, "origin"));
        String destination = normalizeIata(first(params, "destination"));
        String tripType = required(first(params, "trip_type"));
        String collectedAt = required(first(params, "collected_at"));

        if (source == null
                || origin == null
                || destination == null
                || tripType == null
                || collectedAt == null) {
            HttpResponses.badRequest(
                    exchange,
                    "query parameters 'source', 'origin', 'destination', 'trip_type', and 'collected_at' are required");
            return;
        }

        try {
            List<FareCollectionRow> rows = query.rows(source, origin, destination, tripType, collectedAt);
            HttpResponses.json(
                    exchange,
                    200,
                    ApiJson.collectionRowsResponse(
                            source, origin, destination, tripType, collectedAt, rows));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private static String required(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String normalizeIata(String value) {
        String trimmed = required(value);
        if (trimmed == null) {
            return null;
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    private static String first(Map<String, List<String>> query, String key) {
        List<String> values = query.get(key);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }
}
