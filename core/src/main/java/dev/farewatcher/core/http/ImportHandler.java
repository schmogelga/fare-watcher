package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.SQLException;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import dev.farewatcher.core.ingest.IncomingImportResult;

/**
 * {@code POST /v1/import} — import every JSON snapshot currently in the incoming folder.
 *
 * <p>An empty incoming folder is HTTP 200 with zero counts. Quarantined files are reported
 * in the same success payload.
 */
final class ImportHandler implements HttpHandler {

    private final IncomingImportService importService;

    ImportHandler(IncomingImportService importService) {
        this.importService = importService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.methodNotAllowed(exchange);
            return;
        }

        exchange.getRequestBody().readAllBytes();

        try {
            IncomingImportResult result = importService.importIncoming();
            HttpResponses.json(exchange, 200, ApiJson.incomingImported(result));
        } catch (SQLException e) {
            HttpResponses.json(exchange, 500, ApiJson.error("database error"));
        } catch (IOException e) {
            HttpResponses.json(
                    exchange, 500, ApiJson.error("import failed: " + e.getMessage()));
        }
    }
}
