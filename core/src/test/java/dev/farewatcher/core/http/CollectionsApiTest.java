package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

import dev.farewatcher.core.db.Database;
import dev.farewatcher.core.ingest.FarePointRepository;
import dev.farewatcher.core.snapshot.FareRow;
import dev.farewatcher.core.snapshot.Snapshot;

/**
 * R1 {@code GET /v1/collections} and R2 {@code GET /v1/collections/rows} acceptance tests.
 */
class CollectionsApiTest {

    @TempDir
    Path tempDir;

    private ApiServer server;
    private HttpClient client;

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void listsAllCollectionsNewestCollectedAtFirst() throws Exception {
        startSeededServer();

        HttpResponse<String> response = get("/v1/collections");
        assertEquals(200, response.statusCode());
        JsonNode collections = collections(response);
        assertEquals(3, collections.size());

        JsonNode newest = collections.get(0);
        assertEquals("OPO", newest.get("origin").asText());
        assertEquals("GRU", newest.get("destination").asText());
        assertEquals("2026-12-12T09:00:00Z", newest.get("collected_at").asText());
        assertEquals("playwright-generic", newest.get("source").asText());
        assertEquals("one_way", newest.get("trip_type").asText());
        assertEquals(2, newest.get("price_count").asInt());
        assertEquals(List.of("2027-09-10", "2027-10-01"), dates(newest));

        JsonNode middle = collections.get(1);
        assertEquals("POA", middle.get("origin").asText());
        assertEquals("LIS", middle.get("destination").asText());
        assertEquals("2026-12-11T12:00:00Z", middle.get("collected_at").asText());
        assertEquals("test-seed", middle.get("source").asText());
        assertEquals(3, middle.get("price_count").asInt());
        assertEquals(List.of("2027-09-10", "2027-09-17", "2027-10-01"), dates(middle));

        JsonNode oldest = collections.get(2);
        assertEquals("2026-12-10T10:00:00Z", oldest.get("collected_at").asText());
        assertEquals(2, oldest.get("price_count").asInt());
        assertEquals(List.of("2027-09-10", "2027-09-17"), dates(oldest));
    }

    @Test
    void routeFilterKeepsOnlyThatRoute() throws Exception {
        startSeededServer();

        HttpResponse<String> response =
                get("/v1/collections?origin=" + enc("poa") + "&destination=" + enc("lis"));
        assertEquals(200, response.statusCode());
        JsonNode collections = collections(response);
        assertEquals(2, collections.size());
        for (JsonNode collection : collections) {
            assertEquals("POA", collection.get("origin").asText());
            assertEquals("LIS", collection.get("destination").asText());
        }
        assertEquals("2026-12-11T12:00:00Z", collections.get(0).get("collected_at").asText());
        assertEquals("2026-12-10T10:00:00Z", collections.get(1).get("collected_at").asText());
    }

    @Test
    void unknownRouteReturnsEmptyList() throws Exception {
        startSeededServer();

        HttpResponse<String> response = get("/v1/collections?origin=XXX&destination=YYY");
        assertEquals(200, response.statusCode());
        assertEquals(0, collections(response).size());
    }

    @Test
    void emptyDatabaseReturnsEmptyList() throws Exception {
        startEmptyServer();

        HttpResponse<String> response = get("/v1/collections");
        assertEquals(200, response.statusCode());
        assertEquals(0, collections(response).size());
        assertTrue(server.boundAddress().getAddress().isLoopbackAddress());
        assertFalse(server.boundAddress().getAddress().isAnyLocalAddress());
        assertEquals(ApiConfig.DEFAULT_HOST, server.config().host());
        InetAddress address = server.boundAddress().getAddress();
        assertTrue(address.isLoopbackAddress());
    }

    @Test
    void oneRouteFilterAloneIsBadRequest() throws Exception {
        startSeededServer();

        assertEquals(400, get("/v1/collections?origin=POA").statusCode());
        assertEquals(400, get("/v1/collections?destination=LIS").statusCode());
        assertEquals(400, get("/v1/collections?origin=POA&destination=").statusCode());
    }

    @Test
    void sameRouteAndInstantStayDistinctBySource() throws Exception {
        Path dbPath = tempDir.resolve("sources.db");
        try (Connection connection = Database.open(dbPath)) {
            FarePointRepository repository = new FarePointRepository(connection);
            insert(
                    repository,
                    Instant.parse("2026-12-15T14:30:00Z"),
                    "POA",
                    "LIS",
                    "playwright-generic",
                    List.of(row("2027-09-10", 2890.5)));
            insert(
                    repository,
                    Instant.parse("2026-12-15T14:30:00Z"),
                    "POA",
                    "LIS",
                    "other-connector",
                    List.of(row("2027-09-10", 2700.0), row("2027-09-17", 2800.0)));
        }
        startServer(dbPath);

        JsonNode collections = collections(get("/v1/collections"));
        assertEquals(2, collections.size());
        assertEquals("other-connector", collections.get(0).get("source").asText());
        assertEquals("playwright-generic", collections.get(1).get("source").asText());
        assertEquals(2, collections.get(0).get("price_count").asInt());
        assertEquals(1, collections.get(1).get("price_count").asInt());
    }

    @Test
    void rowsReturnsOnlyThatCollectionOrderedByDepartureDate() throws Exception {
        startSeededServer();

        HttpResponse<String> response =
                get(
                        rowsPath(
                                "test-seed",
                                "poa",
                                "lis",
                                "one_way",
                                "2026-12-11T12:00:00Z"));
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("test-seed", body.get("source").asText());
        assertEquals("POA", body.get("origin").asText());
        assertEquals("LIS", body.get("destination").asText());
        assertEquals("one_way", body.get("trip_type").asText());
        assertEquals("2026-12-11T12:00:00Z", body.get("collected_at").asText());

        JsonNode rows = body.get("rows");
        assertEquals(3, rows.size());
        assertEquals("2027-09-10", rows.get(0).get("departure_date").asText());
        assertEquals(2750.0, rows.get(0).get("price").asDouble());
        assertEquals("BRL", rows.get(0).get("currency").asText());
        assertEquals("2027-09-17", rows.get(1).get("departure_date").asText());
        assertEquals(3000.0, rows.get(1).get("price").asDouble());
        assertEquals("2027-10-01", rows.get(2).get("departure_date").asText());
        assertEquals(2650.0, rows.get(2).get("price").asDouble());
    }

    @Test
    void rowsExcludeOtherCollectionsAndRoutes() throws Exception {
        startSeededServer();

        JsonNode otherInstant =
                ApiJson.MAPPER.readTree(
                        get(rowsPath("test-seed", "POA", "LIS", "one_way", "2026-12-10T10:00:00Z"))
                                .body());
        assertEquals(2, otherInstant.get("rows").size());
        assertEquals(2900.0, otherInstant.get("rows").get(0).get("price").asDouble());

        JsonNode otherRoute =
                ApiJson.MAPPER.readTree(
                        get(
                                        rowsPath(
                                                "playwright-generic",
                                                "OPO",
                                                "GRU",
                                                "one_way",
                                                "2026-12-12T09:00:00Z"))
                                .body());
        assertEquals(2, otherRoute.get("rows").size());
        assertEquals("OPO", otherRoute.get("origin").asText());
        for (JsonNode row : otherRoute.get("rows")) {
            assertTrue(row.get("price").asDouble() < 2000.0);
        }
    }

    @Test
    void unknownIdentityReturnsEmptyRows() throws Exception {
        startSeededServer();

        HttpResponse<String> response =
                get(rowsPath("missing-source", "POA", "LIS", "one_way", "2026-12-11T12:00:00Z"));
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(0, body.get("rows").size());
        assertEquals("missing-source", body.get("source").asText());
    }

    @Test
    void incompleteIdentityIsBadRequest() throws Exception {
        startSeededServer();

        assertEquals(400, get("/v1/collections/rows").statusCode());
        assertEquals(
                400,
                get("/v1/collections/rows?origin=POA&destination=LIS&trip_type=one_way&collected_at="
                                + enc("2026-12-11T12:00:00Z"))
                        .statusCode());
        assertEquals(
                400,
                get(rowsPath("test-seed", "POA", "LIS", "one_way", "")).statusCode());
    }

    @Test
    void listCollectionsStillWorksAlongsideRowsRoute() throws Exception {
        startSeededServer();

        assertEquals(3, collections(get("/v1/collections")).size());
    }

    private static String rowsPath(
            String source, String origin, String destination, String tripType, String collectedAt) {
        return "/v1/collections/rows?source="
                + enc(source)
                + "&origin="
                + enc(origin)
                + "&destination="
                + enc(destination)
                + "&trip_type="
                + enc(tripType)
                + "&collected_at="
                + enc(collectedAt);
    }

    private void startSeededServer() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            FarePointRepository repository = new FarePointRepository(connection);
            insert(
                    repository,
                    Instant.parse("2026-12-10T10:00:00Z"),
                    "POA",
                    "LIS",
                    "test-seed",
                    List.of(row("2027-09-17", 3100), row("2027-09-10", 2900)));
            insert(
                    repository,
                    Instant.parse("2026-12-11T12:00:00Z"),
                    "POA",
                    "LIS",
                    "test-seed",
                    List.of(row("2027-10-01", 2650), row("2027-09-10", 2750), row("2027-09-17", 3000)));
            insert(
                    repository,
                    Instant.parse("2026-12-12T09:00:00Z"),
                    "OPO",
                    "GRU",
                    "playwright-generic",
                    List.of(row("2027-10-01", 1800), row("2027-09-10", 1750)));
        }
        startServer(dbPath);
    }

    private void startEmptyServer() throws Exception {
        Path dbPath = tempDir.resolve("empty.db");
        Database.open(dbPath).close();
        startServer(dbPath);
    }

    private void startServer(Path dbPath) throws Exception {
        Path openApiPath = locateOpenApi();
        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath);
        server = ApiServer.start(config, openApiPath);
        client = HttpClient.newHttpClient();
    }

    private JsonNode collections(HttpResponse<String> response) throws Exception {
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        JsonNode collections = body.get("collections");
        assertTrue(collections.isArray());
        return collections;
    }

    private static List<String> dates(JsonNode collection) {
        JsonNode dates = collection.get("departure_dates");
        java.util.ArrayList<String> values = new java.util.ArrayList<>();
        for (JsonNode date : dates) {
            values.add(date.asText());
        }
        return values;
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

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static Path locateOpenApi() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        Path fromRepo = Path.of("docs/openapi-v0.yaml").toAbsolutePath().normalize();
        if (Files.isRegularFile(fromRepo)) {
            return fromRepo;
        }
        throw new IllegalStateException("openapi-v0.yaml not found relative to " + Path.of(".").toAbsolutePath());
    }

    private static void insert(
            FarePointRepository repository,
            Instant collectedAt,
            String origin,
            String destination,
            String source,
            List<FareRow> fares)
            throws Exception {
        repository.insertSnapshot(
                new Snapshot("1", collectedAt, origin, destination, "one_way", source, "BRL", fares));
    }

    private static FareRow row(String departureDate, double price) {
        return new FareRow(departureDate, price);
    }
}
