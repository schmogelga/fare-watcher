package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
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

/**
 * T2 register and list tracked routes over the localhost Core API.
 */
class TrackedRoutesApiTest {

    @TempDir
    Path tempDir;

    private ApiServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath);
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
    void emptyDatabaseReturnsEmptyList() throws Exception {
        HttpResponse<String> response = get("/v1/tracked-routes");
        assertEquals(200, response.statusCode());
        JsonNode routes = ApiJson.MAPPER.readTree(response.body()).get("tracked_routes");
        assertTrue(routes.isArray());
        assertEquals(0, routes.size());
    }

    @Test
    void registerThenListReturnsStoredRoute() throws Exception {
        HttpResponse<String> created = postRegister("POA", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(200, created.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(created.body());
        assertTrue(body.get("id").asLong() > 0);
        assertEquals("POA", body.get("origin").asText());
        assertEquals("LIS", body.get("destination").asText());
        assertEquals("2027-09-10", body.get("from_date").asText());
        assertEquals("2027-09-17", body.get("to_date").asText());
        assertTrue(body.get("created_at").asText().length() > 0);

        HttpResponse<String> listed = get("/v1/tracked-routes");
        assertEquals(200, listed.statusCode());
        JsonNode routes = ApiJson.MAPPER.readTree(listed.body()).get("tracked_routes");
        assertEquals(1, routes.size());
        assertEquals(body.get("id").asLong(), routes.get(0).get("id").asLong());
        assertEquals("2027-09-10", routes.get(0).get("from_date").asText());
        assertEquals("2027-09-17", routes.get(0).get("to_date").asText());
    }

    @Test
    void samePairMayRegisterWithDifferentWindows() throws Exception {
        assertEquals(200, postRegister("poa", "lis", "2027-09-10", "2027-09-17").statusCode());
        assertEquals(200, postRegister("POA", "LIS", "2027-10-01", "2027-10-15").statusCode());

        JsonNode routes = ApiJson.MAPPER.readTree(get("/v1/tracked-routes").body()).get("tracked_routes");
        assertEquals(2, routes.size());
        assertEquals("POA", routes.get(0).get("origin").asText());
        assertEquals("LIS", routes.get(0).get("destination").asText());
        assertEquals("2027-09-10", routes.get(0).get("from_date").asText());
        assertEquals("2027-10-01", routes.get(1).get("from_date").asText());
        assertEquals("2027-10-15", routes.get(1).get("to_date").asText());
    }

    @Test
    void rejectsInvalidIataAndInvertedDates() throws Exception {
        HttpResponse<String> badOrigin = postRegister("P", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(400, badOrigin.statusCode());
        assertTrue(badOrigin.body().contains("origin must be a 3-letter IATA code"));

        HttpResponse<String> inverted = postRegister("POA", "LIS", "2027-09-17", "2027-09-10");
        assertEquals(400, inverted.statusCode());
        assertTrue(inverted.body().contains("from_date must be on or before to_date"));

        HttpResponse<String> unknown = postRegister("ZZZ", "LIS", "2027-09-10", "2027-09-17");
        assertEquals(400, unknown.statusCode());
        assertTrue(unknown.body().contains("origin is not in the airport catalog"));

        JsonNode routes = ApiJson.MAPPER.readTree(get("/v1/tracked-routes").body()).get("tracked_routes");
        assertEquals(0, routes.size());
    }

    @Test
    void bindsLoopbackOnlyByDefault() {
        assertEquals(ApiConfig.DEFAULT_HOST, server.config().host());
        InetAddress address = server.boundAddress().getAddress();
        assertTrue(address.isLoopbackAddress());
    }

    private HttpResponse<String> postRegister(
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
                                + "/v1/tracked-routes");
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

    private static Path locateOpenApi() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (java.nio.file.Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        return Path.of("docs/openapi-v0.yaml").toAbsolutePath().normalize();
    }
}
