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
    void emptyStoreReturnsDefaultSaoPauloTimes() throws Exception {
        HttpResponse<String> response = get("/v1/collect-times");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("America/Sao_Paulo", body.get("timezone").asText());
        assertEquals(2, body.get("times").size());
        assertEquals("10:00", body.get("times").get(0).asText());
        assertEquals("16:00", body.get("times").get(1).asText());
    }

    @Test
    void addThenListIncludesTheNewTime() throws Exception {
        HttpResponse<String> created = post("{\"time\":\"12:30\"}");
        assertEquals(200, created.statusCode());
        JsonNode times = ApiJson.MAPPER.readTree(created.body()).get("times");
        assertEquals(3, times.size());
        assertEquals("10:00", times.get(0).asText());
        assertEquals("12:30", times.get(1).asText());
        assertEquals("16:00", times.get(2).asText());

        JsonNode listed = ApiJson.MAPPER.readTree(get("/v1/collect-times").body()).get("times");
        assertEquals(3, listed.size());
        assertEquals("12:30", listed.get(1).asText());
    }

    @Test
    void rejectsDuplicateInvalidAndLastTimeRemoval() throws Exception {
        assertEquals(400, post("{\"time\":\"10:00\"}").statusCode());
        assertTrue(post("{\"time\":\"10:00\"}").body().contains("already registered"));
        assertEquals(400, post("{\"time\":\"9:00\"}").statusCode());
        assertEquals(400, post("{\"time\":\"10:00:00\"}").statusCode());
        assertEquals(400, post("{}").statusCode());

        assertEquals(200, delete("/v1/collect-times?time=10:00").statusCode());
        HttpResponse<String> last = delete("/v1/collect-times?time=16:00");
        assertEquals(400, last.statusCode());
        assertTrue(last.body().contains("at least one collect time"));
        JsonNode remaining = ApiJson.MAPPER.readTree(get("/v1/collect-times").body()).get("times");
        assertEquals(1, remaining.size());
        assertEquals("16:00", remaining.get(0).asText());
    }

    @Test
    void removeUnknownTimeIsRejected() throws Exception {
        HttpResponse<String> missing = delete("/v1/collect-times?time=12:00");
        assertEquals(400, missing.statusCode());
        assertTrue(missing.body().contains("not registered"));
    }

    private HttpResponse<String> post(String json) throws Exception {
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

    private static Path locateOpenApi() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (java.nio.file.Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        return Path.of("docs/openapi-v0.yaml").toAbsolutePath().normalize();
    }
}
