package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Collect orchestration against a stub or fixture scraper process (no network).
 */
class CollectApiTest {

    @TempDir
    Path tempDir;

    private Path dbPath;
    private Path incomingDir;
    private Path processedDir;
    private Path quarantineDir;
    private Path logFile;
    private ApiServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        dbPath = tempDir.resolve("fare-watcher.db");
        incomingDir = tempDir.resolve("incoming");
        processedDir = tempDir.resolve("processed");
        quarantineDir = tempDir.resolve("quarantine");
        logFile = tempDir.resolve("logs").resolve("scraper.log");
        Files.createDirectories(incomingDir);
        startServer(stub("stub-scraper.sh"), Path.of("/bin/bash"));
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void collectWaitIs180Seconds() {
        assertEquals(180, CollectService.SCRAPE_TIMEOUT_SECONDS);
    }

    @Test
    void collectImportsSnapshotOnServeConnection() throws Exception {
        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("imported", body.get("status").asText());
        assertEquals(1, body.get("inserted_rows").asInt());
        try (var processed = Files.list(processedDir);
                var incomingSnapshots =
                        Files.list(incomingDir).filter(path -> path.getFileName().toString().endsWith(".json"))) {
            assertTrue(processed.findAny().isPresent());
            assertEquals(0, incomingSnapshots.count());
        }

        HttpResponse<String> dates =
                get("/v1/fares/departures?origin=POA&destination=LIS");
        assertEquals(200, dates.statusCode());
        JsonNode inventory = ApiJson.MAPPER.readTree(dates.body());
        assertEquals(1, inventory.get("departure_dates").size());
        assertEquals("2027-09-10", inventory.get("departure_dates").get(0).asText());
    }

    @Test
    void secondCollectWithSameCollectedAtIsIdempotent() throws Exception {
        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        HttpResponse<String> second = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, second.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(second.body());
        assertEquals(0, body.get("inserted_rows").asInt());
    }

    @Test
    void laterCollectInsertsNewPoints() throws Exception {
        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        server.close();
        Path laterStub = tempDir.resolve("stub-later.sh");
        Files.writeString(
                laterStub,
                "#!/usr/bin/env bash\nexport STUB_COLLECTED_AT=2026-12-16T09:00:00Z\nexec /bin/bash "
                        + stub("stub-scraper.sh")
                        + " \"$@\"\n");
        startServer(laterStub, Path.of("/bin/bash"));

        HttpResponse<String> second = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, second.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(second.body());
        assertEquals(1, body.get("inserted_rows").asInt());
    }

    @Test
    void invalidSnapshotIsQuarantined() throws Exception {
        server.close();
        startServer(stub("stub-scraper-invalid.sh"), Path.of("/bin/bash"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(422, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("quarantined", body.get("status").asText());
        try (var quarantined = Files.list(quarantineDir)) {
            assertTrue(quarantined.findAny().isPresent());
        }

        HttpResponse<String> dates =
                get("/v1/fares/departures?origin=POA&destination=LIS");
        JsonNode inventory = ApiJson.MAPPER.readTree(dates.body());
        assertEquals(0, inventory.get("departure_dates").size());
    }

    @Test
    void missingScraperPathFailsClearly() throws Exception {
        server.close();
        startServer(tempDir.resolve("missing-scraper.sh"), Path.of("/bin/bash"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("Scraper path not found"));
    }

    @Test
    void missingNodeExecutableFailsClearly() throws Exception {
        server.close();
        startServer(stub("stub-scraper.sh"), tempDir.resolve("missing-node"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("Node executable not found"));
    }

    @Test
    void collectRejectsInvertedWindow() throws Exception {
        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-17", "2027-09-10");
        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("from_date must be on or before to_date"));
    }

    @Test
    void collectPassesRouteAndWindowWithoutFixtureFlag() throws Exception {
        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, response.statusCode());
        String argv = Files.readString(incomingDir.resolve(".collect-argv"));
        assertTrue(argv.contains("--origin\nPOA"));
        assertTrue(argv.contains("--destination\nLIS"));
        assertTrue(argv.contains("--from-date\n2027-09-10"));
        assertTrue(argv.contains("--to-date\n2027-09-17"));
        assertTrue(argv.contains("--out-dir\n" + incomingDir.toAbsolutePath()));
        assertTrue(argv.contains("--log-file\n" + logFile.toAbsolutePath()));
        assertTrue(argv.contains("--attempt\n1"));
        assertTrue(!argv.contains("--fixture"));
    }

    @Test
    void collectFailureIncludesLastScrapeLogLines() throws Exception {
        server.close();
        startServer(stub("stub-scraper-fail-log.sh"), Path.of("/bin/bash"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(502, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        String error = body.get("error").asText();
        assertTrue(error.contains("Scraper process failed (exit 1): Scrape failed: Date calendar prices did not load"));
        assertTrue(error.contains("Last scraper log:"));
        assertTrue(error.contains("POA-LIS 2027-09-10 2027-09-17 opened the page"));
        assertTrue(error.contains("prices did not appear"));
        assertTrue(error.contains("last completed step: prices did not appear"));
        assertTrue(error.contains("error: Date calendar prices did not load"));
        assertTrue(!error.contains("<html>"));
        assertTrue(!error.toLowerCase().contains("cookie"));
        assertTrue(Files.isRegularFile(logFile));
    }

    @Test
    void fixtureCliCollectImportsSnapshot() throws Exception {
        server.close();
        startServer(stub("fixture-cli-scraper.sh"), Path.of("/bin/bash"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("imported", body.get("status").asText());
        assertTrue(body.get("inserted_rows").asInt() >= 1);
        try (var processed = Files.list(processedDir)) {
            assertTrue(processed.findAny().isPresent());
        }
    }

    @Test
    void liveSampleCliCollectImportsSnapshot() throws Exception {
        server.close();
        startServer(stub("live-sample-cli-scraper.sh"), Path.of("/bin/bash"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("imported", body.get("status").asText());
        assertEquals(2, body.get("inserted_rows").asInt());

        HttpResponse<String> dates = get("/v1/fares/departures?origin=POA&destination=LIS");
        JsonNode inventory = ApiJson.MAPPER.readTree(dates.body());
        assertEquals(2, inventory.get("departure_dates").size());
        try (var processed = Files.list(processedDir)) {
            assertTrue(processed.findAny().isPresent());
        }
    }

    private void startServer(Path scraper, Path node) throws Exception {
        CollectSettings settings =
                new CollectSettings(node, scraper, incomingDir, processedDir, quarantineDir, logFile);
        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath, settings);
        server = ApiServer.start(config, locateOpenApi());
    }

    private HttpResponse<String> postCollect(
            String origin, String destination, String fromDate, String toDate) throws Exception {
        String json =
                """
                {"origin":"%s","destination":"%s","from_date":"%s","to_date":"%s"}
                """
                        .formatted(origin, destination, fromDate, toDate);
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + "/v1/collect");
        HttpRequest request =
                HttpRequest.newBuilder(uri)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                        .build();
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

    private static Path stub(String name) {
        Path fromCore = Path.of("src/test/resources/collect", name).toAbsolutePath().normalize();
        if (Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        Path fromRoot =
                Path.of("core/src/test/resources/collect", name).toAbsolutePath().normalize();
        if (Files.isRegularFile(fromRoot)) {
            return fromRoot;
        }
        throw new IllegalStateException("stub scraper not found: " + name);
    }

    private static Path locateOpenApi() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        return Path.of("docs/openapi-v0.yaml").toAbsolutePath().normalize();
    }
}
