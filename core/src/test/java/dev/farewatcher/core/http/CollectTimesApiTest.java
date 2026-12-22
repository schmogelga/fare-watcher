package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

class CollectTimesApiTest {

    @TempDir
    Path tempDir;

    private ApiServer server;
    private HttpClient client;
    private long trackedRouteId;

    @BeforeEach
    void setUp() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath);
        server = ApiServer.start(config, locateOpenApi());
        client = HttpClient.newHttpClient();
        trackedRouteId = register("POA", "LIS", "2027-09-10", "2027-09-17");
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void newTrackingReturnsDefaultSaoPauloTimes() throws Exception {
        HttpResponse<String> response = get("/v1/collect-times?tracked_route_id=" + trackedRouteId);
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(trackedRouteId, body.get("tracked_route_id").asLong());
        assertEquals("America/Sao_Paulo", body.get("timezone").asText());
        assertEquals(2, body.get("times").size());
        assertEquals("10:00", body.get("times").get(0).asText());
        assertEquals("16:00", body.get("times").get(1).asText());
    }

    @Test
    void addEditThenListIncludesTheChangedTime() throws Exception {
        HttpResponse<String> created =
                post("{\"tracked_route_id\":" + trackedRouteId + ",\"time\":\"12:30\"}");
        assertEquals(200, created.statusCode());
        JsonNode times = ApiJson.MAPPER.readTree(created.body()).get("times");
        assertEquals(3, times.size());
        assertEquals("12:30", times.get(1).asText());

        HttpResponse<String> edited =
                patch(
                        "{\"tracked_route_id\":"
                                + trackedRouteId
                                + ",\"from\":\"12:30\",\"to\":\"13:15\"}");
        assertEquals(200, edited.statusCode());
        JsonNode listed =
                ApiJson.MAPPER.readTree(get("/v1/collect-times?tracked_route_id=" + trackedRouteId).body())
                        .get("times");
        assertEquals(3, listed.size());
        assertEquals("13:15", listed.get(1).asText());
    }

    @Test
    void rejectsDuplicateInvalidLastTimeAndUnknownRoute() throws Exception {
        assertEquals(
                400,
                post("{\"tracked_route_id\":" + trackedRouteId + ",\"time\":\"10:00\"}").statusCode());
        assertTrue(
                post("{\"tracked_route_id\":" + trackedRouteId + ",\"time\":\"10:00\"}")
                        .body()
                        .contains("already registered"));
        assertEquals(
                400, post("{\"tracked_route_id\":" + trackedRouteId + ",\"time\":\"9:00\"}").statusCode());
        assertEquals(
                400,
                post("{\"tracked_route_id\":" + trackedRouteId + ",\"time\":\"10:00:00\"}").statusCode());
        assertEquals(400, post("{}").statusCode());
        assertEquals(400, get("/v1/collect-times").statusCode());
        assertEquals(400, get("/v1/collect-times?tracked_route_id=999").statusCode());

        assertEquals(
                200,
                delete("/v1/collect-times?tracked_route_id=" + trackedRouteId + "&time=10:00")
                        .statusCode());
        HttpResponse<String> last =
                delete("/v1/collect-times?tracked_route_id=" + trackedRouteId + "&time=16:00");
        assertEquals(400, last.statusCode());
        assertTrue(last.body().contains("at least one collect time"));
        JsonNode remaining =
                ApiJson.MAPPER.readTree(get("/v1/collect-times?tracked_route_id=" + trackedRouteId).body())
                        .get("times");
        assertEquals(1, remaining.size());
        assertEquals("16:00", remaining.get(0).asText());
    }

    @Test
    void removeUnknownTimeIsRejected() throws Exception {
        HttpResponse<String> missing =
                delete("/v1/collect-times?tracked_route_id=" + trackedRouteId + "&time=12:00");
        assertEquals(400, missing.statusCode());
        assertTrue(missing.body().contains("not registered"));
    }

    @Test
    void editRejectsUnknownAndDuplicateTimes() throws Exception {
        HttpResponse<String> missing =
                patch(
                        "{\"tracked_route_id\":"
                                + trackedRouteId
                                + ",\"from\":\"12:00\",\"to\":\"13:00\"}");
        assertEquals(400, missing.statusCode());
        assertTrue(missing.body().contains("not registered"));

        HttpResponse<String> duplicate =
                patch(
                        "{\"tracked_route_id\":"
                                + trackedRouteId
                                + ",\"from\":\"10:00\",\"to\":\"16:00\"}");
        assertEquals(400, duplicate.statusCode());
        assertTrue(duplicate.body().contains("already registered"));
    }

    @Test
    void twoTrackingsKeepIndependentTimes() throws Exception {
        long other = register("GRU", "OPO", "2027-11-01", "2027-11-20");
        assertEquals(
                200, post("{\"tracked_route_id\":" + trackedRouteId + ",\"time\":\"12:30\"}").statusCode());
        JsonNode first =
                ApiJson.MAPPER.readTree(get("/v1/collect-times?tracked_route_id=" + trackedRouteId).body())
                        .get("times");
        JsonNode second =
                ApiJson.MAPPER.readTree(get("/v1/collect-times?tracked_route_id=" + other).body())
                        .get("times");
        assertEquals(3, first.size());
        assertEquals("12:30", first.get(1).asText());
        assertEquals(2, second.size());
        assertEquals("10:00", second.get(0).asText());
        assertEquals("16:00", second.get(1).asText());
    }

    private long register(String origin, String destination, String from, String to) throws Exception {
        HttpResponse<String> response =
                postPath(
                        "/v1/tracked-routes",
                        """
                        {"origin":"%s","destination":"%s","from_date":"%s","to_date":"%s"}
                        """
                                .formatted(origin, destination, from, to));
        assertEquals(200, response.statusCode());
        return ApiJson.MAPPER.readTree(response.body()).get("id").asLong();
    }

    private HttpResponse<String> post(String json) throws Exception {
        return postPath("/v1/collect-times", json);
    }

    private HttpResponse<String> postPath(String path, String json) throws Exception {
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

    private HttpResponse<String> patch(String json) throws Exception {
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + "/v1/collect-times");
        HttpRequest request =
                HttpRequest.newBuilder(uri)
                        .header("Content-Type", "application/json")
                        .method("PATCH", HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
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

    private static Path locateOpenApi() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (java.nio.file.Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        return Path.of("docs/openapi-v0.yaml").toAbsolutePath().normalize();
    }
}
