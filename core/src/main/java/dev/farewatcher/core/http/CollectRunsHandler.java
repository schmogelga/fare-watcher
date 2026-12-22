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
 * {@code GET /v1/collect-runs} — Collect runs newest first, each with the saved scraper log.
 * Incoming-folder imports stay out of this list.
 *
 * <p>Query by {@code tracked_route_id} while that registration exists. After the tracking is
 * deleted, the same runs stay readable by origin, destination, and departure window, or by
 * listing every Collect run.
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
        String rawOrigin = first(query, "origin");
        String rawDestination = first(query, "destination");
        String rawFrom = first(query, "from_date");
        String rawTo = first(query, "to_date");
        boolean hasId = rawId != null && !rawId.isBlank();
        boolean hasWindowField =
                present(rawOrigin) || present(rawDestination) || present(rawFrom) || present(rawTo);

        if (hasId && hasWindowField) {
            HttpResponses.badRequest(
                    exchange, "query by tracked_route_id or by origin, destination, from_date, and to_date");
            return;
        }

        try {
            if (hasId) {
                listByTrackedRoute(exchange, rawId);
                return;
            }
            if (hasWindowField) {
                listByWindow(exchange, rawOrigin, rawDestination, rawFrom, rawTo);
                return;
            }
            HttpResponses.json(exchange, 200, ApiJson.collectRunsResponse((Long) null, collectRuns.listAllNewestFirst()));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void listByTrackedRoute(HttpExchange exchange, String rawId) throws IOException, SQLException {
        long id;
        try {
            id = Long.parseLong(rawId.trim());
        } catch (NumberFormatException e) {
            HttpResponses.badRequest(exchange, "tracked_route_id must be an integer");
            return;
        }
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
    }

    private void listByWindow(
            HttpExchange exchange, String rawOrigin, String rawDestination, String rawFrom, String rawTo)
            throws IOException, SQLException {
        String origin = CollectService.normalizeIata(rawOrigin);
        String destination = CollectService.normalizeIata(rawDestination);
        String fromDate = CollectService.normalizeDate(rawFrom);
        String toDate = CollectService.normalizeDate(rawTo);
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
        List<CollectRun> runs = collectRuns.listForRoute(origin, destination, fromDate, toDate);
        HttpResponses.json(exchange, 200, ApiJson.collectRunsResponse((Long) null, runs));
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static String first(Map<String, List<String>> query, String key) {
        List<String> values = query.get(key);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }
}
