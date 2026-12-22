package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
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
 * T4 list Collect runs for one selected tracked route.
 */
class CollectRunsApiTest {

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
        startServer(stub("stub-scraper-success-log.sh"));
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void listsRunsForSelectedRouteNewestFirstWithLogs() throws Exception {
        long poaLis = register("POA", "LIS", "2027-09-10", "2027-09-17");
        long gruOpo = register("GRU", "OPO", "2027-11-01", "2027-11-20");

        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        server.close();
        startServer(stub("stub-scraper-fail-log.sh"));
        assertEquals(502, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        server.close();
        startServer(stub("stub-scraper-success-log.sh"));
        assertEquals(200, postCollect("GRU", "OPO", "2027-11-01", "2027-11-20").statusCode());

        JsonNode poaRuns = getRuns(poaLis);
        assertEquals(poaLis, poaRuns.get("tracked_route_id").asLong());
        assertEquals(2, poaRuns.get("runs").size());
        JsonNode newest = poaRuns.get("runs").get(0);
        JsonNode earlier = poaRuns.get("runs").get(1);
        assertEquals("failed", newest.get("status").asText());
        assertEquals("manual", newest.get("trigger").asText());
        assertTrue(newest.get("scraper_log").asText().contains("prices did not appear"));
        assertEquals("imported", earlier.get("status").asText());
        assertTrue(earlier.get("scraper_log").asText().contains("kept 1 day"));
        assertEquals("POA", newest.get("origin").asText());
        assertEquals("LIS", newest.get("destination").asText());

        JsonNode gruRuns = getRuns(gruOpo);
        assertEquals(1, gruRuns.get("runs").size());
        assertEquals("GRU", gruRuns.get("runs").get(0).get("origin").asText());
        assertEquals("OPO", gruRuns.get("runs").get(0).get("destination").asText());
        assertTrue(gruRuns.get("runs").get(0).get("scraper_log").asText().contains("GRU-OPO"));
    }

    @Test
    void unknownRouteReturnsEmptyList() throws Exception {
        JsonNode body = getRuns(99);
        assertEquals(99, body.get("tracked_route_id").asLong());
        assertEquals(0, body.get("runs").size());
    }

    @Test
    void selectedRouteWithNoRunsReturnsEmptyList() throws Exception {
        long id = register("POA", "LIS", "2027-09-10", "2027-09-17");
        JsonNode body = getRuns(id);
        assertEquals(0, body.get("runs").size());
    }

    @Test
    void collectRunLogIncludesAttemptWhenTheStubWritesNone() throws Exception {
        server.close();
        startServer(stub("stub-scraper.sh"));
        long id = register("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());

        JsonNode run = getRuns(id).get("runs").get(0);
        assertEquals("imported", run.get("status").asText());
        assertTrue(run.get("scraper_log").isTextual());
        assertTrue(run.get("scraper_log").asText().contains("Collect attempt 1 of 3"));
        assertTrue(run.get("scraper_log").asText().contains("Scraper calendar-price wait: 20 seconds"));
    }

    @Test
    void omittedQueryListsEveryCollectRunNewestFirst() throws Exception {
        register("POA", "LIS", "2027-09-10", "2027-09-17");
        register("GRU", "OPO", "2027-11-01", "2027-11-20");
        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        assertEquals(200, postCollect("GRU", "OPO", "2027-11-01", "2027-11-20").statusCode());

        HttpResponse<String> response = get("/v1/collect-runs");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertTrue(body.get("tracked_route_id").isNull());
        assertEquals(2, body.get("runs").size());
        assertEquals("GRU", body.get("runs").get(0).get("origin").asText());
        assertEquals("POA", body.get("runs").get(1).get("origin").asText());
    }

    @Test
    void windowQueryListsRunsWithoutATrackedRouteId() throws Exception {
        long id = register("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        HttpResponse<String> deleted = delete("/v1/tracked-routes?id=" + id);
        assertEquals(200, deleted.statusCode());

        JsonNode byId = getRuns(id);
        assertEquals(0, byId.get("runs").size());

        HttpResponse<String> byWindow =
                get("/v1/collect-runs?origin=POA&destination=LIS&from_date=2027-09-10&to_date=2027-09-17");
        assertEquals(200, byWindow.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(byWindow.body());
        assertTrue(body.get("tracked_route_id").isNull());
        assertEquals(1, body.get("runs").size());
        assertEquals("imported", body.get("runs").get(0).get("status").asText());
        assertTrue(body.get("runs").get(0).get("scraper_log").asText().contains("kept 1 day"));
    }

    @Test
    void incompleteWindowQueryIs400() throws Exception {
        HttpResponse<String> response = get("/v1/collect-runs?origin=POA&destination=LIS");
        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("from_date"));
    }

    @Test
    void bindsLoopbackOnlyByDefault() {
        InetAddress address = server.boundAddress().getAddress();
        assertTrue(address.isLoopbackAddress());
    }

    private long register(String origin, String destination, String fromDate, String toDate)
            throws Exception {
        String json =
                """
                {"origin":"%s","destination":"%s","from_date":"%s","to_date":"%s"}
                """
                        .formatted(origin, destination, fromDate, toDate);
        HttpResponse<String> response = post("/v1/tracked-routes", json);
        assertEquals(200, response.statusCode());
        return ApiJson.MAPPER.readTree(response.body()).get("id").asLong();
    }

    private JsonNode getRuns(long trackedRouteId) throws Exception {
        HttpResponse<String> response = get("/v1/collect-runs?tracked_route_id=" + trackedRouteId);
        assertEquals(200, response.statusCode());
        return ApiJson.MAPPER.readTree(response.body());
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
