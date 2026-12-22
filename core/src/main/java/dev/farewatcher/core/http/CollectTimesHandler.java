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

/**
 * {@code GET /v1/collect-times} — shared Collect times, or the defaults when none are saved.
 * {@code POST /v1/collect-times} — add one {@code HH:mm} America/Sao_Paulo time.
 * {@code DELETE /v1/collect-times?time=} — remove one time. At least one time stays.
 */
final class CollectTimesHandler implements HttpHandler {

    private final CollectTimeRepository repository;
    private final Object dbLock;
    private final Runnable onChanged;

    CollectTimesHandler(CollectTimeRepository repository, Object dbLock, Runnable onChanged) {
        this.repository = repository;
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
        if ("DELETE".equalsIgnoreCase(exchange.getRequestMethod())) {
            remove(exchange);
            return;
        }
        HttpResponses.methodNotAllowed(exchange);
    }

    private void list(HttpExchange exchange) throws IOException {
        try {
            List<String> times;
            synchronized (dbLock) {
                times = repository.listEffective();
            }
            HttpResponses.json(exchange, 200, ApiJson.collectTimesResponse(times));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void add(HttpExchange exchange) throws IOException {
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

        String time = CollectTimes.normalize(text(body, "time"));
        if (time == null) {
            HttpResponses.badRequest(exchange, "time must be HH:mm");
            return;
        }
        try {
            CollectTimeRepository.AddResult result;
            List<String> times;
            synchronized (dbLock) {
                result = repository.add(time);
                times = repository.listEffective();
            }
            if (result == CollectTimeRepository.AddResult.DUPLICATE) {
                HttpResponses.badRequest(exchange, "time is already registered");
                return;
            }
            onChanged.run();
            HttpResponses.json(exchange, 200, ApiJson.collectTimesResponse(times));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        }
    }

    private void remove(HttpExchange exchange) throws IOException {
        Map<String, List<String>> query =
                FareHistoryHandler.parseQuery(exchange.getRequestURI().getRawQuery());
        String time = CollectTimes.normalize(first(query, "time"));
        if (time == null) {
            HttpResponses.badRequest(exchange, "time must be HH:mm");
            return;
        }
        try {
            CollectTimeRepository.RemoveResult result;
            List<String> times;
            synchronized (dbLock) {
                result = repository.remove(time);
                times = repository.listEffective();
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
            HttpResponses.json(exchange, 200, ApiJson.collectTimesResponse(times));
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

    private static String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asText();
    }
}
