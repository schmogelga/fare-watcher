package dev.farewatcher.core.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.db.AirportCatalog;
import dev.farewatcher.core.db.TrackedRoute;
import dev.farewatcher.core.db.TrackedRouteRepository;

/**
 * {@code GET /v1/tracked-routes} — registered tracked routes in registration order.
 * {@code POST /v1/tracked-routes} — register origin, destination, and departure window.
 * {@code DELETE /v1/tracked-routes} — remove one registration and its Collect times.
 * Collect runs, fare points, airports, and snapshot files stay. Pause and window edit
 * stay out of this pass. A new tracking starts with 10:00 and 16:00 America/Sao_Paulo.
 */
final class TrackedRoutesHandler implements HttpHandler {

    private final Connection connection;
    private final TrackedRouteRepository repository;
    private final Object dbLock;
    private final Runnable onChanged;

    TrackedRoutesHandler(Connection connection) {
        this(connection, new Object(), null);
    }

    TrackedRoutesHandler(Connection connection, Object dbLock, Runnable onChanged) {
        this.connection = connection;
        this.repository = new TrackedRouteRepository(connection);
        this.dbLock = dbLock;
        this.onChanged = onChanged == null ? () -> {} : onChanged;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            list(exchange);
            return;
        }
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            register(exchange);
            return;
        }
        if ("DELETE".equalsIgnoreCase(exchange.getRequestMethod())) {
            delete(exchange);
            return;
        }
        HttpResponses.methodNotAllowed(exchange);
    }

    private void list(HttpExchange exchange) throws IOException {
        try {
            List<TrackedRoute> routes;
            synchronized (dbLock) {
                routes = repository.list();
            }
            HttpResponses.json(exchange, 200, ApiJson.trackedRoutesResponse(routes));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void register(HttpExchange exchange) throws IOException {
        JsonNode body;
        try {
            String raw = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                HttpResponses.badRequest(exchange, "JSON body is required");
                return;
            }
            body = ApiJson.MAPPER.readTree(raw);
        } catch (IOException e) {
            HttpResponses.badRequest(exchange, "JSON body is invalid");
            return;
        }

        String origin = CollectService.normalizeIata(text(body, "origin"));
        String destination = CollectService.normalizeIata(text(body, "destination"));
        String fromDate = CollectService.normalizeDate(text(body, "from_date"));
        String toDate = CollectService.normalizeDate(text(body, "to_date"));

        if (origin == null) {
            HttpResponses.badRequest(exchange, "origin must be a 3-letter IATA code");
            return;
        }
        if (destination == null) {
            HttpResponses.badRequest(exchange, "destination must be a 3-letter IATA code");
            return;
        }
        if (fromDate == null) {
            HttpResponses.badRequest(exchange, "from_date must be YYYY-MM-DD");
            return;
        }
        if (toDate == null) {
            HttpResponses.badRequest(exchange, "to_date must be YYYY-MM-DD");
            return;
        }
        if (fromDate.compareTo(toDate) > 0) {
            HttpResponses.badRequest(exchange, "from_date must be on or before to_date");
            return;
        }

        try {
            TrackedRoute saved;
            synchronized (dbLock) {
                if (!catalogContains(origin)) {
                    HttpResponses.badRequest(exchange, "origin is not in the airport catalog");
                    return;
                }
                if (!catalogContains(destination)) {
                    HttpResponses.badRequest(exchange, "destination is not in the airport catalog");
                    return;
                }
                saved = repository.save(origin, destination, fromDate, toDate);
            }
            onChanged.run();
            HttpResponses.json(exchange, 200, ApiJson.trackedRoute(saved));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void delete(HttpExchange exchange) throws IOException {
        Map<String, List<String>> query =
                FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        String rawId = first(query, "id");
        if (rawId == null || rawId.isBlank()) {
            HttpResponses.badRequest(exchange, "query parameter 'id' is required");
            return;
        }
        long id;
        try {
            id = Long.parseLong(rawId.trim());
        } catch (NumberFormatException e) {
            HttpResponses.badRequest(exchange, "id must be an integer");
            return;
        }
        try {
            int deletedRows;
            synchronized (dbLock) {
                deletedRows = repository.delete(id) ? 1 : 0;
            }
            onChanged.run();
            HttpResponses.json(exchange, 200, ApiJson.deletedTrackedRoute(id, deletedRows));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private static String first(Map<String, List<String>> query, String key) {
        List<String> values = query.get(key);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }

    private boolean catalogContains(String iata) throws SQLException {
        for (AirportCatalog.Airport airport : AirportCatalog.list(connection, iata)) {
            if (iata.equals(airport.iata())) {
                return true;
            }
        }
        return false;
    }

    private static String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asText();
    }
}
