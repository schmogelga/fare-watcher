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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Serve schedule: Collect each registered route at that route's saved America/Sao_Paulo
 * times. A new tracking starts with 10:00 and 16:00.
 */
class TrackedCollectScheduleTest {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    @TempDir
    Path tempDir;

    private Path dbPath;
    private Path incomingDir;
    private Path processedDir;
    private Path quarantineDir;
    private Path logFile;
    private ApiServer server;
    private ManualScheduleClock clock;
    private final HttpClient client = HttpClient.newHttpClient();

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void collectsRegisteredRoutesAtTenAndSixteenInRegistrationOrder() throws Exception {
        start(saoPaulo(2026, 12, 22, 9, 0, 0), stub("stub-scraper-record-order.sh"));
        long first = register("POA", "LIS", "2027-09-10", "2027-09-17");
        long second = register("GRU", "OPO", "2027-11-01", "2027-11-20");
        long samePair = register("POA", "LIS", "2027-09-20", "2027-09-27");

        clock.set(saoPaulo(2026, 12, 22, 10, 0, 0));
        waitForRunCount(first, 1);
        waitForRunCount(second, 1);
        waitForRunCount(samePair, 1);
        assertEquals(
                List.of(
                        "POA LIS 2027-09-10 2027-09-17",
                        "GRU OPO 2027-11-01 2027-11-20",
                        "POA LIS 2027-09-20 2027-09-27"),
                Files.readAllLines(incomingDir.resolve(".collect-order")));

        JsonNode morning = getRuns(first).get("runs").get(0);
        assertEquals("scheduled", morning.get("trigger").asText());
        assertEquals("imported", morning.get("status").asText());
        assertEquals("POA", morning.get("origin").asText());
        assertEquals("LIS", morning.get("destination").asText());
        assertEquals("2027-09-10", morning.get("from_date").asText());
        assertEquals("2027-09-17", morning.get("to_date").asText());
        assertTrue(morning.get("scraper_log").asText().contains("opened the page"));
        assertFalse(morning.get("scraper_log").asText().contains("--fixture"));

        clock.set(saoPaulo(2026, 12, 22, 16, 0, 0));
        waitForRunCount(first, 2);
        waitForRunCount(second, 2);
        waitForRunCount(samePair, 2);
        assertEquals("scheduled", getRuns(first).get("runs").get(0).get("trigger").asText());
        assertEquals(6, Files.readAllLines(incomingDir.resolve(".collect-order")).size());
    }

    @Test
    void deletedTrackingIsSkippedOnTheNextSlot() throws Exception {
        start(saoPaulo(2026, 12, 22, 9, 0, 0), stub("stub-scraper-record-order.sh"));
        long kept = register("POA", "LIS", "2027-09-10", "2027-09-17");
        long removed = register("GRU", "OPO", "2027-11-01", "2027-11-20");

        clock.set(saoPaulo(2026, 12, 22, 10, 0, 0));
        waitForRunCount(kept, 1);
        waitForRunCount(removed, 1);

        HttpResponse<String> deleted = delete("/v1/tracked-routes?id=" + removed);
        assertEquals(200, deleted.statusCode());
        assertEquals(1, ApiJson.MAPPER.readTree(deleted.body()).get("deleted_rows").asInt());

        clock.set(saoPaulo(2026, 12, 22, 16, 0, 0));
        waitForRunCount(kept, 2);
        Thread.sleep(300);
        JsonNode keptRuns =
                ApiJson.MAPPER.readTree(
                                get(
                                                "/v1/collect-runs?origin=GRU&destination=OPO&from_date=2027-11-01&to_date=2027-11-20")
                                        .body())
                        .get("runs");
        assertEquals(1, keptRuns.size());
        assertEquals(
                List.of(
                        "POA LIS 2027-09-10 2027-09-17",
                        "GRU OPO 2027-11-01 2027-11-20",
                        "POA LIS 2027-09-10 2027-09-17"),
                Files.readAllLines(incomingDir.resolve(".collect-order")));
        assertEquals(0, getRuns(removed).get("runs").size());
    }

    @Test
    void missedSlotDoesNotCatchUpWhenServeStartsLate() throws Exception {
        start(saoPaulo(2026, 12, 22, 10, 5, 0), stub("stub-scraper-record-order.sh"));
        long route = register("POA", "LIS", "2027-09-10", "2027-09-17");

        clock.set(saoPaulo(2026, 12, 22, 10, 6, 0));
        Thread.sleep(300);
        assertEquals(0, getRuns(route).get("runs").size());
        assertFalse(Files.exists(incomingDir.resolve(".collect-order")));

        clock.set(saoPaulo(2026, 12, 22, 16, 0, 0));
        waitForRunCount(route, 1);
        assertEquals("scheduled", getRuns(route).get("runs").get(0).get("trigger").asText());
    }

    @Test
    void startingExactlyAtTenCollectsOnce() throws Exception {
        dbPath = tempDir.resolve("fare-watcher.db");
        long route;
        try (var connection = dev.farewatcher.core.db.Database.open(dbPath)) {
            route =
                    new dev.farewatcher.core.db.TrackedRouteRepository(connection)
                            .save("POA", "LIS", "2027-09-10", "2027-09-17")
                            .id();
        }
        start(saoPaulo(2026, 12, 22, 10, 0, 0), stub("stub-scraper-record-order.sh"));
        waitForRunCount(route, 1);
        Thread.sleep(200);
        assertEquals(1, getRuns(route).get("runs").size());
        assertEquals("scheduled", getRuns(route).get("runs").get(0).get("trigger").asText());
    }

    @Test
    void scheduledCollectWaitsForTheIngestLock() throws Exception {
        start(saoPaulo(2026, 12, 22, 9, 0, 0), stub("stub-scraper-delay.sh"));
        long route = register("GRU", "OPO", "2027-11-01", "2027-11-20");

        Thread manual =
                new Thread(
                        () -> {
                            try {
                                postCollect("POA", "LIS", "2027-09-10", "2027-09-17");
                            } catch (Exception e) {
                                throw new RuntimeException(e);
                            }
                        });
        manual.start();
        Thread.sleep(200);
        clock.set(saoPaulo(2026, 12, 22, 10, 0, 0));
        manual.join(10_000);
        waitForRunCount(route, 1);

        JsonNode scheduled = getRuns(route).get("runs").get(0);
        assertEquals("scheduled", scheduled.get("trigger").asText());
        assertEquals("imported", scheduled.get("status").asText());
        HttpResponse<String> processed = get("/v1/collections?origin=POA&destination=LIS");
        assertEquals(200, processed.statusCode());
        assertEquals(1, ApiJson.MAPPER.readTree(processed.body()).get("collections").size());
    }

    @Test
    void collectsAtASavedExtraTime() throws Exception {
        start(saoPaulo(2026, 12, 22, 11, 0, 0), stub("stub-scraper-record-order.sh"));
        long route = register("POA", "LIS", "2027-09-10", "2027-09-17");
        HttpResponse<String> added =
                post("/v1/collect-times", "{\"tracked_route_id\":" + route + ",\"time\":\"12:30\"}");
        assertEquals(200, added.statusCode());

        clock.set(saoPaulo(2026, 12, 22, 12, 30, 0));
        waitForRunCount(route, 1);
        assertEquals("scheduled", getRuns(route).get("runs").get(0).get("trigger").asText());
    }

    @Test
    void removedDefaultTimeDoesNotCollect() throws Exception {
        start(saoPaulo(2026, 12, 22, 9, 0, 0), stub("stub-scraper-record-order.sh"));
        long route = register("POA", "LIS", "2027-09-10", "2027-09-17");
        HttpResponse<String> removed =
                delete("/v1/collect-times?tracked_route_id=" + route + "&time=10:00");
        assertEquals(200, removed.statusCode());

        clock.set(saoPaulo(2026, 12, 22, 10, 0, 0));
        Thread.sleep(400);
        assertEquals(0, getRuns(route).get("runs").size());

        clock.set(saoPaulo(2026, 12, 22, 16, 0, 0));
        waitForRunCount(route, 1);
    }

    @Test
    void missedSavedTimeDoesNotCatchUpWhenServeStartsLate() throws Exception {
        dbPath = tempDir.resolve("fare-watcher.db");
        long route;
        try (var connection = dev.farewatcher.core.db.Database.open(dbPath)) {
            route =
                    new dev.farewatcher.core.db.TrackedRouteRepository(connection)
                            .save("POA", "LIS", "2027-09-10", "2027-09-17")
                            .id();
            new dev.farewatcher.core.db.CollectTimeRepository(connection).add(route, "12:30");
        }
        start(saoPaulo(2026, 12, 22, 12, 35, 0), stub("stub-scraper-record-order.sh"));

        clock.set(saoPaulo(2026, 12, 22, 12, 36, 0));
        Thread.sleep(300);
        assertEquals(0, getRuns(route).get("runs").size());

        clock.set(saoPaulo(2026, 12, 22, 16, 0, 0));
        waitForRunCount(route, 1);
    }

    @Test
    void collectsOnlyTheRouteThatSavedThatTime() throws Exception {
        start(saoPaulo(2026, 12, 22, 9, 0, 0), stub("stub-scraper-record-order.sh"));
        long morning = register("POA", "LIS", "2027-09-10", "2027-09-17");
        long extra = register("GRU", "OPO", "2027-11-01", "2027-11-20");
        assertEquals(
                200,
                delete("/v1/collect-times?tracked_route_id=" + extra + "&time=10:00").statusCode());
        assertEquals(
                200,
                post("/v1/collect-times", "{\"tracked_route_id\":" + extra + ",\"time\":\"12:30\"}")
                        .statusCode());

        clock.set(saoPaulo(2026, 12, 22, 10, 0, 0));
        waitForRunCount(morning, 1);
        Thread.sleep(300);
        assertEquals(0, getRuns(extra).get("runs").size());
        assertEquals(
                List.of("POA LIS 2027-09-10 2027-09-17"),
                Files.readAllLines(incomingDir.resolve(".collect-order")));

        clock.set(saoPaulo(2026, 12, 22, 12, 30, 0));
        waitForRunCount(extra, 1);
        assertEquals(1, getRuns(morning).get("runs").size());
        assertEquals(
                List.of(
                        "POA LIS 2027-09-10 2027-09-17",
                        "GRU OPO 2027-11-01 2027-11-20"),
                Files.readAllLines(incomingDir.resolve(".collect-order")));
    }

    @Test
    void failedScheduledRouteDoesNotStopTheNextRoute() throws Exception {
        start(saoPaulo(2026, 12, 22, 9, 0, 0), stub("stub-scraper-fail-poa.sh"));
        long failing = register("POA", "LIS", "2027-09-10", "2027-09-17");
        long second = register("GRU", "OPO", "2027-11-01", "2027-11-20");
        clock.set(saoPaulo(2026, 12, 22, 10, 0, 0));
        waitForRunCount(failing, 1);
        waitForRunCount(second, 1);
        assertEquals("failed", getRuns(failing).get("runs").get(0).get("status").asText());
        assertEquals("scheduled", getRuns(failing).get("runs").get(0).get("trigger").asText());
        assertTrue(getRuns(failing).get("runs").get(0).get("scraper_log").asText().contains("opened the page"));
        assertEquals("imported", getRuns(second).get("runs").get(0).get("status").asText());
        assertEquals("scheduled", getRuns(second).get("runs").get(0).get("trigger").asText());
        assertEquals(
                List.of(
                        "POA LIS 2027-09-10 2027-09-17",
                        "POA LIS 2027-09-10 2027-09-17",
                        "POA LIS 2027-09-10 2027-09-17",
                        "GRU OPO 2027-11-01 2027-11-20"),
                Files.readAllLines(incomingDir.resolve(".collect-order")));
        String failingLog = getRuns(failing).get("runs").get(0).get("scraper_log").asText();
        assertTrue(failingLog.contains("Collect attempt 1 of 3"));
        assertTrue(failingLog.contains("Waiting 20 seconds before attempt 2"));
        assertTrue(failingLog.contains("Collect attempt 3 of 3"));
        assertTrue(failingLog.contains("Scraper calendar-price wait: 120 seconds"));
    }

    private void start(Instant now, Path scraper) throws Exception {
        dbPath = tempDir.resolve("fare-watcher.db");
        incomingDir = tempDir.resolve("incoming");
        processedDir = tempDir.resolve("processed");
        quarantineDir = tempDir.resolve("quarantine");
        logFile = tempDir.resolve("logs").resolve("scraper.log");
        Files.createDirectories(incomingDir);
        Files.createDirectories(processedDir);
        Files.createDirectories(quarantineDir);
        clock = new ManualScheduleClock(now);
        CollectSettings settings =
                new CollectSettings(
                        Path.of("/bin/bash"),
                        scraper,
                        incomingDir,
                        processedDir,
                        quarantineDir,
                        logFile);
        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath, settings);
        server = ApiServer.start(config, locateOpenApi(), clock);
    }

    private long register(String origin, String destination, String from, String to) throws Exception {
        HttpResponse<String> response =
                post(
                        "/v1/tracked-routes",
                        """
                        {"origin":"%s","destination":"%s","from_date":"%s","to_date":"%s"}
                        """
                                .formatted(origin, destination, from, to));
        assertEquals(200, response.statusCode());
        return ApiJson.MAPPER.readTree(response.body()).get("id").asLong();
    }

    private HttpResponse<String> postCollect(
            String origin, String destination, String fromDate, String toDate) throws Exception {
        return post(
                "/v1/collect",
                """
                {"origin":"%s","destination":"%s","from_date":"%s","to_date":"%s"}
                """
                        .formatted(origin, destination, fromDate, toDate));
    }

    private JsonNode getRuns(long trackedRouteId) throws Exception {
        HttpResponse<String> response = get("/v1/collect-runs?tracked_route_id=" + trackedRouteId);
        assertEquals(200, response.statusCode());
        return ApiJson.MAPPER.readTree(response.body());
    }

    private void waitForRunCount(long trackedRouteId, int expected) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        JsonNode body = getRuns(trackedRouteId);
        while (body.get("runs").size() < expected && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
            body = getRuns(trackedRouteId);
        }
        assertEquals(expected, body.get("runs").size(), body.toString());
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + path);
        HttpRequest request =
                HttpRequest.newBuilder(uri)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                        .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> delete(String pathAndQuery) throws Exception {
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + pathAndQuery);
        HttpRequest request = HttpRequest.newBuilder(uri).DELETE().build();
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

    private static Instant saoPaulo(
            int year, int month, int day, int hour, int minute, int second) {
        return LocalDateTime.of(year, month, day, hour, minute, second).atZone(ZONE).toInstant();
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
