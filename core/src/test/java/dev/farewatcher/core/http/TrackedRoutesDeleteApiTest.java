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
 * Deleting a tracking removes only that registration. Collected fares and Collect runs stay.
 */
class TrackedRoutesDeleteApiTest {

    @TempDir
    Path tempDir;

    private Path incomingDir;
    private Path processedDir;
    private Path quarantineDir;
    private Path logFile;
    private ApiServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        incomingDir = tempDir.resolve("incoming");
        processedDir = tempDir.resolve("processed");
        quarantineDir = tempDir.resolve("quarantine");
        logFile = tempDir.resolve("logs").resolve("scraper.log");
        Files.createDirectories(incomingDir);
        CollectSettings settings =
                new CollectSettings(
                        Path.of("/bin/bash"),
                        stub("stub-scraper-success-log.sh"),
                        incomingDir,
                        processedDir,
                        quarantineDir,
                        logFile);
        ApiConfig config =
                new ApiConfig(ApiConfig.DEFAULT_HOST, 0, tempDir.resolve("fare-watcher.db"), settings);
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
    void deleteRemovesRegistrationAndKeepsFaresAndCollectRuns() throws Exception {
        long poaLis = register("POA", "LIS", "2027-09-10", "2027-09-17");
        long gruOpo = register("GRU", "OPO", "2027-11-01", "2027-11-20");
        assertEquals(200, postCollect("POA", "LIS", "2027-09-10", "2027-09-17").statusCode());
        assertEquals(200, postCollect("GRU", "OPO", "2027-11-01", "2027-11-20").statusCode());

        HttpResponse<String> deleted = delete("/v1/tracked-routes?id=" + poaLis);
        assertEquals(200, deleted.statusCode());
        JsonNode deletedBody = ApiJson.MAPPER.readTree(deleted.body());
        assertEquals(poaLis, deletedBody.get("id").asLong());
        assertEquals(1, deletedBody.get("deleted_rows").asInt());

        JsonNode remaining = ApiJson.MAPPER.readTree(get("/v1/tracked-routes").body()).get("tracked_routes");
        assertEquals(1, remaining.size());
        assertEquals(gruOpo, remaining.get(0).get("id").asLong());

        JsonNode collections = ApiJson.MAPPER.readTree(get("/v1/collections").body()).get("collections");
        assertEquals(2, collections.size());

        JsonNode history =
                ApiJson.MAPPER.readTree(
                        get("/v1/fares/history?origin=POA&destination=LIS&departure_date=2027-09-10")
                                .body());
        assertTrue(history.get("series").size() > 0);

        JsonNode keptRuns =
                ApiJson.MAPPER.readTree(
                                get(
                                                "/v1/collect-runs?origin=POA&destination=LIS&from_date=2027-09-10&to_date=2027-09-17")
                                        .body())
                        .get("runs");
        assertEquals(1, keptRuns.size());
        assertEquals("imported", keptRuns.get(0).get("status").asText());
        assertTrue(keptRuns.get(0).get("scraper_log").asText().contains("kept 1 day"));

        JsonNode otherRuns = ApiJson.MAPPER.readTree(get("/v1/collect-runs?tracked_route_id=" + gruOpo).body());
        assertEquals(1, otherRuns.get("runs").size());
        assertEquals("GRU", otherRuns.get("runs").get(0).get("origin").asText());
    }

    @Test
    void repeatDeleteReturnsZeroDeletedRows() throws Exception {
        long id = register("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(1, ApiJson.MAPPER.readTree(delete("/v1/tracked-routes?id=" + id).body()).get("deleted_rows").asInt());
        HttpResponse<String> again = delete("/v1/tracked-routes?id=" + id);
        assertEquals(200, again.statusCode());
        assertEquals(0, ApiJson.MAPPER.readTree(again.body()).get("deleted_rows").asInt());
        assertEquals(
                0,
                ApiJson.MAPPER.readTree(get("/v1/tracked-routes").body()).get("tracked_routes").size());
    }

    @Test
    void missingOrInvalidIdIs400() throws Exception {
        HttpResponse<String> missing = delete("/v1/tracked-routes");
        assertEquals(400, missing.statusCode());
        assertTrue(missing.body().contains("id"));

        HttpResponse<String> invalid = delete("/v1/tracked-routes?id=abc");
        assertEquals(400, invalid.statusCode());
        assertTrue(invalid.body().contains("id must be an integer"));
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
