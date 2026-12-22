package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.db.CollectRun;
import dev.farewatcher.core.db.CollectRunRepository;
import dev.farewatcher.core.db.TrackedRoute;
import dev.farewatcher.core.db.TrackedRouteRepository;

/**
 * {@code GET /v1/collect-runs} — Collect runs for one selected tracked route, newest first,
 * each with the saved scraper log. Incoming-folder imports stay out of this list.
 */
final class CollectRunsHandler implements HttpHandler {

    private final TrackedRouteRepository trackedRoutes;
    private final CollectRunRepository collectRuns;

    CollectRunsHandler(Connection connection) {
        this.trackedRoutes = new TrackedRouteRepository(connection);
        this.collectRuns = new CollectRunRepository(connection);
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

        Map<String, List<String>> query = FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        String rawId = first(query, "tracked_route_id");
        if (rawId == null || rawId.isBlank()) {
            HttpResponses.badRequest(exchange, "query parameter 'tracked_route_id' is required");
            return;
        }
        long id;
        try {
            id = Long.parseLong(rawId.trim());
        } catch (NumberFormatException e) {
            HttpResponses.badRequest(exchange, "tracked_route_id must be an integer");
            return;
        }

        try {
            Optional<TrackedRoute> route = trackedRoutes.find(id);
            if (route.isEmpty()) {
                HttpResponses.json(exchange, 200, ApiJson.collectRunsResponse(id, List.of()));
                return;
            }
            TrackedRoute selected = route.get();
            List<CollectRun> runs =
                    collectRuns.listForRoute(
                            selected.origin(),
                            selected.destination(),
                            selected.fromDate(),
                            selected.toDate());
            HttpResponses.json(exchange, 200, ApiJson.collectRunsResponse(id, runs));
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
