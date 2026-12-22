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
import dev.farewatcher.core.ingest.FarePointRepository;

/**
 * {@code GET /v1/collections} — stored fare collections, optional route filter.
 * {@code DELETE /v1/collections} — delete one snapshot identity.
 */
final class CollectionsHandler implements HttpHandler {

    private final FareCollectionQuery query;
    private final FarePointRepository repository;

    CollectionsHandler(FareCollectionQuery query, FarePointRepository repository) {
        this.query = query;
        this.repository = repository;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            list(exchange);
            return;
        }
        if ("DELETE".equalsIgnoreCase(exchange.getRequestMethod())) {
            delete(exchange);
            return;
        }
        HttpResponses.methodNotAllowed(exchange);
    }

    private void list(HttpExchange exchange) throws IOException {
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

    private void delete(HttpExchange exchange) throws IOException {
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
            int deleted = repository.deleteCollection(source, origin, destination, tripType, collectedAt);
            HttpResponses.json(exchange, 200, ApiJson.deletedRows(deleted));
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
