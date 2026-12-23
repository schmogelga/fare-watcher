package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.farewatcher.core.db.CollectRun;
import dev.farewatcher.core.db.CollectRunRepository;
import dev.farewatcher.core.db.Database;

/**
 * T3: each Collect copies that run's scraper log into SQLite. Incoming import stays out.
 */
class CollectRunPersistTest {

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
        client = HttpClient.newHttpClient();
        startServer(stub("stub-scraper-success-log.sh"));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void successfulCollectSavesFilteredLogAndCollectedAt() throws Exception {
        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, response.statusCode());

        List<CollectRun> runs = loadRuns("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(1, runs.size());
        CollectRun run = runs.get(0);
        assertEquals(CollectRunRepository.STATUS_IMPORTED, run.status());
        assertEquals(CollectRunRepository.TRIGGER_MANUAL, run.trigger());
        assertEquals("2026-12-15T14:30:00Z", run.collectedAt());
        assertTrue(run.scraperLog().contains("opened the page"));
        assertTrue(run.scraperLog().contains("kept 1 day"));
        assertFalse(run.scraperLog().contains("<html>"));
        assertFalse(run.scraperLog().toLowerCase().contains("cookie"));
        assertTrue(run.startedAt().length() > 0);
        assertTrue(run.finishedAt().length() > 0);
    }

    @Test
    void laterCollectDoesNotEraseEarlierSavedLog() throws Exception {
        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        server.close();
        startServer(stub("stub-scraper-fail-log.sh"));

        HttpResponse<String> failed = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(502, failed.statusCode());

        List<CollectRun> runs = loadRuns("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(2, runs.size());
        CollectRun newest = runs.get(0);
        CollectRun earlier = runs.get(1);
        assertEquals(CollectRunRepository.STATUS_FAILED, newest.status());
        assertTrue(newest.scraperLog().contains("prices did not appear"));
        assertFalse(newest.scraperLog().contains("<html>"));
        assertEquals(CollectRunRepository.STATUS_IMPORTED, earlier.status());
        assertTrue(earlier.scraperLog().contains("kept 1 day"));
        assertTrue(Files.isRegularFile(logFile));
        String liveLog = Files.readString(logFile);
        assertTrue(liveLog.contains("prices did not appear"));
        assertFalse(liveLog.contains("kept 1 day"));
    }

    @Test
    void failedCollectWithoutSnapshotKeepsLog() throws Exception {
        server.close();
        startServer(stub("stub-scraper-fail-log.sh"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(502, response.statusCode());

        List<CollectRun> runs = loadRuns("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(1, runs.size());
        CollectRun run = runs.get(0);
        assertEquals(CollectRunRepository.STATUS_FAILED, run.status());
        assertTrue(run.collectedAt() == null || run.collectedAt().isBlank());
        assertTrue(run.scraperLog().contains("error: Date calendar prices did not load"));
        assertTrue(run.error().contains("Scraper process failed"));
    }

    @Test
    void stubCollectWithoutLogStoresEmptyLog() throws Exception {
        server.close();
        startServer(stub("stub-scraper.sh"));

        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        List<CollectRun> runs = loadRuns("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(1, runs.size());
        assertTrue(runs.get(0).scraperLog().contains("Collect attempt 1 of 3"));
        assertTrue(runs.get(0).scraperLog().contains("Scraper calendar-price wait: 60 seconds"));
        assertEquals(CollectRunRepository.STATUS_IMPORTED, runs.get(0).status());
    }

    @Test
    void incomingImportDoesNotCreateCollectRun() throws Exception {
        Path snapshot = incomingDir.resolve("manual.json");
        Files.writeString(
                snapshot,
                """
                {
                  "schema_version": "1",
                  "collected_at": "2026-12-16T14:30:00Z",
                  "origin": "POA",
                  "destination": "LIS",
                  "trip_type": "one_way",
                  "source": "playwright-generic",
                  "currency": "BRL",
                  "fares": [ { "departure_date": "2027-09-10", "price": 900.0 } ]
                }
                """);
        HttpResponse<String> imported = post("/v1/import", "");
        assertEquals(200, imported.statusCode());

        try (Connection connection = Database.open(dbPath)) {
            assertEquals(0, new CollectRunRepository(connection).count());
        }
    }

    private List<CollectRun> loadRuns(
            String origin, String destination, String fromDate, String toDate) throws Exception {
        try (Connection connection = Database.open(dbPath)) {
            return new CollectRunRepository(connection)
                    .listForRoute(origin, destination, fromDate, toDate);
        }
    }

    private void startServer(Path scraper) throws Exception {
        CollectSettings settings =
                new CollectSettings(
                        Path.of("/bin/bash"),
                        scraper,
                        incomingDir,
                        processedDir,
                        quarantineDir,
                        logFile);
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
        return post("/v1/collect", json);
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + path);
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri);
        if (json == null || json.isBlank()) {
            builder.POST(HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Path stub(String name) {
        Path fromCore = Path.of("src/test/resources/collect", name).toAbsolutePath().normalize();
        if (Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        return Path.of("core/src/test/resources/collect", name).toAbsolutePath().normalize();
    }

    private static Path locateOpenApi() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        return Path.of("docs/openapi-v0.yaml").toAbsolutePath().normalize();
    }
}
