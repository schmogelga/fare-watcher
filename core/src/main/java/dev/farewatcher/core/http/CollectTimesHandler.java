package dev.farewatcher.core.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.db.CollectTimeRepository;
import dev.farewatcher.core.db.CollectTimes;
import dev.farewatcher.core.db.TrackedRouteRepository;

/**
 * {@code GET /v1/collect-times?tracked_route_id=} — Collect times for one tracking.
 * {@code POST /v1/collect-times} — add one {@code HH:mm} America/Sao_Paulo time.
 * {@code PATCH /v1/collect-times} — edit one existing time on that tracking.
 * {@code DELETE /v1/collect-times?tracked_route_id=&time=} — remove one time. At least
 * one time stays.
 */
final class CollectTimesHandler implements HttpHandler {

    private final CollectTimeRepository repository;
    private final TrackedRouteRepository trackedRoutes;
    private final Object dbLock;
    private final Runnable onChanged;

    CollectTimesHandler(
            CollectTimeRepository repository,
            TrackedRouteRepository trackedRoutes,
            Object dbLock,
            Runnable onChanged) {
        this.repository = repository;
        this.trackedRoutes = trackedRoutes;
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
            add(exchange);
            return;
        }
        if ("PATCH".equalsIgnoreCase(exchange.getRequestMethod())) {
            edit(exchange);
            return;
        }
        if ("DELETE".equalsIgnoreCase(exchange.getRequestMethod())) {
            remove(exchange);
            return;
        }
        HttpResponses.methodNotAllowed(exchange);
    }

    private void list(HttpExchange exchange) throws IOException {
        Map<String, List<String>> query =
                FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        Long trackedRouteId = parseId(first(query, "tracked_route_id"));
        if (trackedRouteId == null) {
            HttpResponses.badRequest(exchange, "tracked_route_id must be an integer");
            return;
        }
        try {
            List<String> times;
            synchronized (dbLock) {
                if (trackedRoutes.find(trackedRouteId).isEmpty()) {
                    HttpResponses.badRequest(exchange, "tracked route is not registered");
                    return;
                }
                times = repository.list(trackedRouteId);
            }
            HttpResponses.json(exchange, 200, ApiJson.collectTimesResponse(trackedRouteId, times));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void add(HttpExchange exchange) throws IOException {
        JsonNode body = readJson(exchange);
        if (body == null) {
            return;
        }
        Long trackedRouteId = parseId(text(body, "tracked_route_id"));
        if (trackedRouteId == null) {
            HttpResponses.badRequest(exchange, "tracked_route_id must be an integer");
            return;
        }
        String time = CollectTimes.normalize(text(body, "time"));
        if (time == null) {
            HttpResponses.badRequest(exchange, "time must be HH:mm");
            return;
        }
        try {
            CollectTimeRepository.AddResult result;
            List<String> times;
            synchronized (dbLock) {
                result = repository.add(trackedRouteId, time);
                times = repository.list(trackedRouteId);
            }
            if (result == CollectTimeRepository.AddResult.UNKNOWN_ROUTE) {
                HttpResponses.badRequest(exchange, "tracked route is not registered");
                return;
            }
            if (result == CollectTimeRepository.AddResult.DUPLICATE) {
                HttpResponses.badRequest(exchange, "time is already registered");
                return;
            }
            onChanged.run();
            HttpResponses.json(exchange, 200, ApiJson.collectTimesResponse(trackedRouteId, times));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void edit(HttpExchange exchange) throws IOException {
        JsonNode body = readJson(exchange);
        if (body == null) {
            return;
        }
        Long trackedRouteId = parseId(text(body, "tracked_route_id"));
        if (trackedRouteId == null) {
            HttpResponses.badRequest(exchange, "tracked_route_id must be an integer");
            return;
        }
        String from = CollectTimes.normalize(text(body, "from"));
        String to = CollectTimes.normalize(text(body, "to"));
        if (from == null || to == null) {
            HttpResponses.badRequest(exchange, "time must be HH:mm");
            return;
        }
        try {
            CollectTimeRepository.EditResult result;
            List<String> times;
            synchronized (dbLock) {
                result = repository.edit(trackedRouteId, from, to);
                times = repository.list(trackedRouteId);
            }
            if (result == CollectTimeRepository.EditResult.UNKNOWN_ROUTE) {
                HttpResponses.badRequest(exchange, "tracked route is not registered");
                return;
            }
            if (result == CollectTimeRepository.EditResult.NOT_FOUND) {
                HttpResponses.badRequest(exchange, "time is not registered");
                return;
            }
            if (result == CollectTimeRepository.EditResult.DUPLICATE) {
                HttpResponses.badRequest(exchange, "time is already registered");
                return;
            }
            onChanged.run();
            HttpResponses.json(exchange, 200, ApiJson.collectTimesResponse(trackedRouteId, times));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void remove(HttpExchange exchange) throws IOException {
        Map<String, List<String>> query =
                FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        Long trackedRouteId = parseId(first(query, "tracked_route_id"));
        if (trackedRouteId == null) {
            HttpResponses.badRequest(exchange, "tracked_route_id must be an integer");
            return;
        }
        String time = CollectTimes.normalize(first(query, "time"));
        if (time == null) {
            HttpResponses.badRequest(exchange, "time must be HH:mm");
            return;
        }
        try {
            CollectTimeRepository.RemoveResult result;
            List<String> times;
            synchronized (dbLock) {
                result = repository.remove(trackedRouteId, time);
                times = repository.list(trackedRouteId);
            }
            if (result == CollectTimeRepository.RemoveResult.UNKNOWN_ROUTE) {
                HttpResponses.badRequest(exchange, "tracked route is not registered");
                return;
            }
            if (result == CollectTimeRepository.RemoveResult.NOT_FOUND) {
                HttpResponses.badRequest(exchange, "time is not registered");
                return;
            }
            if (result == CollectTimeRepository.RemoveResult.LAST_TIME) {
                HttpResponses.badRequest(exchange, "at least one collect time is required");
                return;
            }
            onChanged.run();
            HttpResponses.json(exchange, 200, ApiJson.collectTimesResponse(trackedRouteId, times));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private JsonNode readJson(HttpExchange exchange) throws IOException {
        try {
            String raw = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                HttpResponses.badRequest(exchange, "JSON body is required");
                return null;
            }
            return ApiJson.MAPPER.readTree(raw);
        } catch (IOException e) {
            HttpResponses.badRequest(exchange, "JSON body is invalid");
            return null;
        }
    }

    private static Long parseId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String first(Map<String, List<String>> query, String key) {
        List<String> values = query.get(key);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }

    private static String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asText();
    }
}
