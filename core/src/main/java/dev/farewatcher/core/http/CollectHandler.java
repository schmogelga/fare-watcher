package dev.farewatcher.core.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

/**
 * {@code POST /v1/collect} — run the fixture scraper, then import on the serve DB connection.
 */
final class CollectHandler implements HttpHandler {

    private final CollectService collectService;

    CollectHandler(CollectService collectService) {
        this.collectService = collectService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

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
            CollectService.CollectOutcome outcome =
                    collectService.collect(origin, destination, fromDate, toDate);
            if (!outcome.importResult().success()) {
                HttpResponses.json(
                        exchange,
                        422,
                        ApiJson.collectQuarantined(outcome));
                return;
            }
            HttpResponses.json(exchange, 200, ApiJson.collectImported(outcome));
        } catch (CollectService.CollectException e) {
            HttpResponses.json(exchange, e.status(), ApiJson.error(e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            HttpResponses.json(exchange, 500, ApiJson.error("collect interrupted"));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        } catch (IOException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("collect failed: " + e.getMessage()));
        }
    }

    private static String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asText();
    }
}
