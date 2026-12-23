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
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

import dev.farewatcher.core.db.CollectRun;
import dev.farewatcher.core.db.CollectRunRepository;
import dev.farewatcher.core.db.Database;

/**
 * Core retries a failed Collect up to 3 attempts. Tests inject a recording waiter so CI
 * does not sleep the real 20-second and 60-second intervals, and use a stub scraper.
 */
class CollectRetryApiTest {

    @TempDir
    Path tempDir;

    private Path dbPath;
    private Path incomingDir;
    private Path processedDir;
    private Path quarantineDir;
    private Path logFile;
    private ApiServer server;
    private RecordingCollectRetryWaiter waiter;
    private final HttpClient client = HttpClient.newHttpClient();

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void retryConstantsMatchTheCollectPolicy() {
        assertEquals(3, CollectService.MAX_ATTEMPTS);
        assertEquals(20, CollectService.WAIT_BEFORE_SECOND_ATTEMPT_SECONDS);
        assertEquals(60, CollectService.WAIT_BEFORE_THIRD_ATTEMPT_SECONDS);
        assertEquals(60, CollectService.priceWaitSeconds(1));
        assertEquals(90, CollectService.priceWaitSeconds(2));
        assertEquals(120, CollectService.priceWaitSeconds(3));
        assertEquals(Duration.ofSeconds(20), CollectService.waitBeforeAttempt(2));
        assertEquals(Duration.ofSeconds(60), CollectService.waitBeforeAttempt(3));
    }

    @Test
    void firstAttemptSuccessDoesNotRetry() throws Exception {
        start(stub("stub-scraper-success-log.sh"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, response.statusCode());
        assertEquals("imported", ApiJson.MAPPER.readTree(response.body()).get("status").asText());
        assertTrue(waiter.waits().isEmpty());

        CollectRun run = loadRuns().get(0);
        assertEquals(CollectRunRepository.STATUS_IMPORTED, run.status());
        assertTrue(run.scraperLog().contains("Collect attempt 1 of 3"));
        assertTrue(run.scraperLog().contains("Scraper calendar-price wait: 60 seconds"));
        assertTrue(run.scraperLog().contains("Collect attempt 1 succeeded"));
        assertFalse(run.scraperLog().contains("Collect attempt 2 of 3"));
    }

    @Test
    void stubFailureThenSuccessImportsAfterTheFirstWait() throws Exception {
        start(stub("stub-scraper-fail-then-succeed.sh"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("imported", body.get("status").asText());
        assertEquals(1, body.get("inserted_rows").asInt());
        assertEquals(List.of(Duration.ofSeconds(20)), waiter.waits());
        assertEquals("2", Files.readString(incomingDir.resolve(".collect-attempts")).trim());
        assertEquals(List.of("1", "2"), Files.readAllLines(incomingDir.resolve(".collect-attempt-args")));

        HttpResponse<String> dates = get("/v1/fares/departures?origin=POA&destination=LIS");
        assertEquals(200, dates.statusCode());
        assertEquals(1, ApiJson.MAPPER.readTree(dates.body()).get("departure_dates").size());

        CollectRun run = loadRuns().get(0);
        assertEquals(1, loadRuns().size());
        assertEquals(CollectRunRepository.STATUS_IMPORTED, run.status());
        String log = run.scraperLog();
        assertTrue(log.contains("Collect attempt 1 of 3"));
        assertTrue(log.contains("Scraper calendar-price wait: 60 seconds"));
        assertTrue(log.contains("Collect attempt 1 failed:"));
        assertTrue(log.contains("Date calendar prices did not load"));
        assertTrue(log.contains("Waiting 20 seconds before attempt 2"));
        assertTrue(log.contains("Collect attempt 2 of 3"));
        assertTrue(log.contains("Scraper calendar-price wait: 90 seconds"));
        assertTrue(log.contains("attempt 2 calendar-price wait 90 seconds"));
        assertTrue(log.contains("Collect attempt 2 succeeded"));
        assertFalse(log.contains("Collect attempt 3 of 3"));
        assertFalse(log.contains("Waiting 60 seconds"));
    }

    @Test
    void threeScraperFailuresKeepTheLastErrorAndFullLog() throws Exception {
        start(stub("stub-scraper-fail-log.sh"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(502, response.statusCode());
        String error = ApiJson.MAPPER.readTree(response.body()).get("error").asText();
        assertTrue(error.contains("Scraper process failed (exit 1): Scrape failed: Date calendar prices did not load"));
        assertEquals(
                List.of(Duration.ofSeconds(20), Duration.ofSeconds(60)),
                waiter.waits());

        List<CollectRun> runs = loadRuns();
        assertEquals(1, runs.size());
        CollectRun run = runs.get(0);
        assertEquals(CollectRunRepository.STATUS_FAILED, run.status());
        assertTrue(run.error().contains("Date calendar prices did not load"));
        String log = run.scraperLog();
        assertTrue(log.contains("Collect attempt 1 of 3"));
        assertTrue(log.contains("Scraper calendar-price wait: 60 seconds"));
        assertTrue(log.contains("Waiting 20 seconds before attempt 2"));
        assertTrue(log.contains("Collect attempt 2 of 3"));
        assertTrue(log.contains("Scraper calendar-price wait: 90 seconds"));
        assertTrue(log.contains("Waiting 60 seconds before attempt 3"));
        assertTrue(log.contains("Collect attempt 3 of 3"));
        assertTrue(log.contains("Scraper calendar-price wait: 120 seconds"));
        assertTrue(log.contains("Collect attempt 3 failed:"));
        assertTrue(log.contains("error: Date calendar prices did not load"));
        assertFalse(log.contains("<html>"));
    }

    @Test
    void quarantinedSnapshotDoesNotRetry() throws Exception {
        start(stub("stub-scraper-invalid.sh"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(422, response.statusCode());
        assertEquals("quarantined", ApiJson.MAPPER.readTree(response.body()).get("status").asText());
        assertTrue(waiter.waits().isEmpty());
        CollectRun run = loadRuns().get(0);
        assertEquals(CollectRunRepository.STATUS_QUARANTINED, run.status());
        assertTrue(run.scraperLog().contains("Collect attempt 1 succeeded"));
        assertFalse(run.scraperLog().contains("Collect attempt 2 of 3"));
    }

    @Test
    void missingScraperPathDoesNotRetry() throws Exception {
        start(tempDir.resolve("missing-scraper.sh"));

        HttpResponse<String> response = postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("Scraper path not found"));
        assertTrue(waiter.waits().isEmpty());
        assertEquals(1, loadRuns().size());
        assertEquals(CollectRunRepository.STATUS_FAILED, loadRuns().get(0).status());
    }

    private void start(Path scraper) throws Exception {
        dbPath = tempDir.resolve("fare-watcher.db");
        incomingDir = tempDir.resolve("incoming");
        processedDir = tempDir.resolve("processed");
        quarantineDir = tempDir.resolve("quarantine");
        logFile = tempDir.resolve("logs").resolve("scraper.log");
        Files.createDirectories(incomingDir);
        waiter = new RecordingCollectRetryWaiter();
        CollectSettings settings =
                new CollectSettings(
                        Path.of("/bin/bash"),
                        scraper,
                        incomingDir,
                        processedDir,
                        quarantineDir,
                        logFile);
        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath, settings);
        server = ApiServer.start(config, locateOpenApi(), null, waiter);
    }

    private List<CollectRun> loadRuns() throws Exception {
        try (Connection connection = Database.open(dbPath)) {
            return new CollectRunRepository(connection)
                    .listForRoute("POA", "LIS", "2027-09-10", "2027-09-17");
        }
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
