package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.db.AirportCatalog;

/**
 * {@code GET /v1/airports} — local IATA + city catalog, optional case-insensitive {@code q} filter.
 */
final class AirportsHandler implements HttpHandler {

    private final Connection connection;

    AirportsHandler(Connection connection) {
        this.connection = connection;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

        Map<String, List<String>> query = FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        String q = first(query, "q");

        try {
            HttpResponses.json(exchange, 200, ApiJson.airportsResponse(AirportCatalog.list(connection, q)));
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
}
