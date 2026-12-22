package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * {@code POST /v1/import} against the serve SQLite connection (no network, no live site).
 */
class ImportApiTest {

    @TempDir
    Path tempDir;

    private Path dbPath;
    private Path incomingDir;
    private Path processedDir;
    private Path quarantineDir;
    private ApiServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        dbPath = tempDir.resolve("fare-watcher.db");
        incomingDir = tempDir.resolve("incoming");
        processedDir = tempDir.resolve("processed");
        quarantineDir = tempDir.resolve("quarantine");
        Files.createDirectories(incomingDir);
        Files.createDirectories(processedDir);
        Files.createDirectories(quarantineDir);
        CollectSettings settings =
                new CollectSettings(
                        Path.of("/bin/bash"),
                        tempDir.resolve("unused-scraper.sh"),
                        incomingDir,
                        processedDir,
                        quarantineDir,
                        tempDir.resolve("logs").resolve("scraper.log"));
        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath, settings);
        server = ApiServer.start(config, locateOpenApi());
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void emptyIncomingFolderIsSuccessWithZeroCounts() throws Exception {
        HttpResponse<String> response = postImport();
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("imported", body.get("status").asText());
        assertEquals(0, body.get("imported_files").asInt());
        assertEquals(0, body.get("inserted_rows").asInt());
        assertEquals(0, body.get("quarantined_files").asInt());
    }

    @Test
    void importsValidSnapshotsOnServeConnection() throws Exception {
        copyFixture("snapshot-v1-valid.json", incomingDir.resolve("valid.json"));

        HttpResponse<String> response = postImport();
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(1, body.get("imported_files").asInt());
        assertEquals(3, body.get("inserted_rows").asInt());
        assertEquals(0, body.get("quarantined_files").asInt());
        assertFalse(Files.exists(incomingDir.resolve("valid.json")));
        assertTrue(Files.exists(processedDir.resolve("valid.json")));

        HttpResponse<String> dates = get("/v1/fares/departures?origin=POA&destination=LIS");
        assertEquals(200, dates.statusCode());
        JsonNode inventory = ApiJson.MAPPER.readTree(dates.body());
        assertEquals(3, inventory.get("departure_dates").size());
    }

    @Test
    void mixedValidAndInvalidFilesReportCounts() throws Exception {
        copyFixture("snapshot-v1-valid.json", incomingDir.resolve("valid.json"));
        copyFixture(
                "snapshot-v1-invalid-missing-currency.json", incomingDir.resolve("invalid.json"));
        Path keptProcessed = processedDir.resolve("keep-processed.json");
        Path keptQuarantine = quarantineDir.resolve("keep-quarantine.json");
        Files.writeString(keptProcessed, "{}");
        Files.writeString(keptQuarantine, "{}");

        HttpResponse<String> response = postImport();
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(1, body.get("imported_files").asInt());
        assertEquals(3, body.get("inserted_rows").asInt());
        assertEquals(1, body.get("quarantined_files").asInt());
        assertTrue(Files.exists(processedDir.resolve("valid.json")));
        assertTrue(Files.exists(quarantineDir.resolve("invalid.json")));
        assertTrue(Files.exists(keptProcessed));
        assertTrue(Files.exists(keptQuarantine));
        assertEquals(0, countJson(incomingDir));
    }

    @Test
    void reimportCopiedSnapshotInsertsNoNewRows() throws Exception {
        copyFixture("snapshot-v1-valid.json", incomingDir.resolve("first.json"));
        assertEquals(200, postImport().statusCode());

        copyFixture("snapshot-v1-valid.json", incomingDir.resolve("second.json"));
        HttpResponse<String> second = postImport();
        assertEquals(200, second.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(second.body());
        assertEquals(1, body.get("imported_files").asInt());
        assertEquals(0, body.get("inserted_rows").asInt());
        assertEquals(0, body.get("quarantined_files").asInt());
        assertEquals(2, countJson(processedDir));
    }

    @Test
    void getImportIsMethodNotAllowed() throws Exception {
        HttpResponse<String> response = get("/v1/import");
        assertEquals(405, response.statusCode());
    }

    @Test
    void bindsLoopbackForImport() {
        assertEquals("127.0.0.1", server.boundAddress().getHostString());
    }

    private HttpResponse<String> postImport() throws Exception {
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + "/v1/import");
        HttpRequest request = HttpRequest.newBuilder(uri).POST(HttpRequest.BodyPublishers.noBody()).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String pathAndQuery) throws Exception {
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + pathAndQuery);
        HttpRequest request = HttpRequest.newBuilder(uri).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void copyFixture(String name, Path target) throws IOException {
        try (InputStream stream = ImportApiTest.class.getResourceAsStream("/fixtures/" + name)) {
            if (stream == null) {
                throw new IllegalStateException("Missing test fixture on classpath: /fixtures/" + name);
            }
            Files.copy(stream, target);
        }
    }

    private static long countJson(Path dir) throws IOException {
        try (var stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .count();
        }
    }

    private static Path locateOpenApi() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        return Path.of("docs/openapi-v0.yaml").toAbsolutePath().normalize();
    }
}
