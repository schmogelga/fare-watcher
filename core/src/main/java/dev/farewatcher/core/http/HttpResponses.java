package dev.farewatcher.core.http;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;

/**
 * Small JSON response helpers for JDK {@link com.sun.net.httpserver.HttpServer}.
 */
final class HttpResponses {

    private HttpResponses() {}

    static void json(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = ApiJson.MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    static void text(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    static void badRequest(HttpExchange exchange, String message) throws IOException {
        json(exchange, 400, ApiJson.error(message));
    }

    static void notFound(HttpExchange exchange) throws IOException {
        json(exchange, 404, ApiJson.error("not found"));
    }

    static void methodNotAllowed(HttpExchange exchange) throws IOException {
        json(exchange, 405, Map.of("error", "method not allowed"));
    }
}
