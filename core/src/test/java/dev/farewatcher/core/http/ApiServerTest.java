package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

import dev.farewatcher.core.db.Database;
import dev.farewatcher.core.ingest.FarePointRepository;
import dev.farewatcher.core.snapshot.FareRow;
import dev.farewatcher.core.snapshot.Snapshot;

/**
 * M4.1–M4.5 Core HTTP API acceptance tests against a seeded SQLite DB.
 */
class ApiServerTest {

    private static final String ORIGIN = "POA";
    private static final String DEST = "LIS";
    private static final String DEP_A = "2027-09-10";
    private static final String DEP_B = "2027-09-17";
    private static final String DEP_C = "2027-10-01";

    @TempDir
    Path tempDir;

    private Path dbPath;
    private Path openApiPath;
    private ApiServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        dbPath = tempDir.resolve("fare-watcher.db");
        openApiPath = locateOpenApi();
        seedDatabase(dbPath);

        ApiConfig config = new ApiConfig(ApiConfig.DEFAULT_HOST, 0, dbPath);
        server = ApiServer.start(config, openApiPath);
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void healthReturns200OnLoopback() throws Exception {
        HttpResponse<String> response = get("/health");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals("ok", body.get("status").asText());
    }

    @Test
    void bindsLoopbackOnlyByDefault() {
        assertEquals(ApiConfig.DEFAULT_HOST, server.config().host());
        InetAddress address = server.boundAddress().getAddress();
        assertNotNull(address);
        assertTrue(address.isLoopbackAddress(), "default bind must be loopback");
        assertFalse(address.isAnyLocalAddress(), "must not bind 0.0.0.0 by default");
    }

    @Test
    void historyReturnsSeriesCheapestAndBestBuy() throws Exception {
        String path =
                "/v1/fares/history?origin="
                        + enc(ORIGIN)
                        + "&destination="
                        + enc(DEST)
                        + "&departure_date="
                        + enc(DEP_A)
                        + "&departure_date="
                        + enc(DEP_B)
                        + "&departure_date="
                        + enc(DEP_C);

        HttpResponse<String> response = get(path);
        assertEquals(200, response.statusCode());

        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(ORIGIN, body.get("origin").asText());
        assertEquals(DEST, body.get("destination").asText());
        assertEquals(3, body.get("departure_dates").size());

        // M4.3 series: DEP_A has three calendar days; day 10 min is 2800
        JsonNode series = body.get("series");
        assertTrue(series.isArray());
        assertEquals(9, series.size());
        boolean foundDay10 = false;
        for (JsonNode point : series) {
            if (DEP_A.equals(point.get("departure_date").asText())
                    && "2026-12-10".equals(point.get("calendar_day").asText())) {
                assertEquals(2800.0, point.get("min_price").asDouble());
                assertEquals("BRL", point.get("currency").asText());
                foundDay10 = true;
            }
        }
        assertTrue(foundDay10);

        // M4.4 cheapest: latest day C@2800
        JsonNode cheapest = body.get("cheapest_departure");
        assertEquals(DEP_C, cheapest.get("departure_date").asText());
        assertEquals(2800.0, cheapest.get("price").asDouble());
        assertEquals("2026-12-12", cheapest.get("as_of_calendar_day").asText());

        // M4.4 best buy moments: one per selected departure with data
        JsonNode bestBuys = body.get("best_buy_moments");
        assertEquals(3, bestBuys.size());
        Map<String, JsonNode> byDep = new java.util.HashMap<>();
        for (JsonNode moment : bestBuys) {
            byDep.put(moment.get("departure_date").asText(), moment);
        }
        assertEquals(2750.0, byDep.get(DEP_A).get("min_price").asDouble());
        assertEquals("2026-12-11", byDep.get(DEP_A).get("calendar_day").asText());
        assertEquals(2650.0, byDep.get(DEP_C).get("min_price").asDouble());
    }

    @Test
    void historyRequiresRouteAndDepartureDates() throws Exception {
        assertEquals(400, get("/v1/fares/history").statusCode());
        assertEquals(
                400,
                get("/v1/fares/history?origin=POA&destination=LIS").statusCode());
        assertEquals(
                400,
                get("/v1/fares/history?origin=POA&departure_date=2027-09-10").statusCode());
    }

    @Test
    void historyEmptyInsightsWhenNoMatchingRows() throws Exception {
        HttpResponse<String> response =
                get(
                        "/v1/fares/history?origin=XXX&destination=YYY&departure_date="
                                + enc("2099-01-01"));
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(0, body.get("series").size());
        assertTrue(body.get("cheapest_departure").isNull());
        assertEquals(0, body.get("best_buy_moments").size());
    }

    @Test
    void openApiDocumentIsServedAndMatchesHandlers() throws Exception {
        assertTrue(Files.isRegularFile(openApiPath), "docs/openapi-v0.yaml must be checked in");
        String yaml = Files.readString(openApiPath, StandardCharsets.UTF_8);
        assertTrue(yaml.contains("/health"));
        assertTrue(yaml.contains("/v1/fares/history"));
        assertTrue(yaml.contains("/v1/fares/departures"));
        assertTrue(yaml.contains("/v1/airports"));
        assertTrue(yaml.contains("/v1/collect"));
        assertTrue(yaml.contains("/v1/collect-times"));
        assertTrue(yaml.contains("/v1/import"));
        assertTrue(yaml.contains("/v1/collections"));
        assertTrue(yaml.contains("/v1/collections/rows"));
        assertTrue(yaml.contains("/v1/fares"));
        assertTrue(yaml.contains("cheapest_departure"));
        assertTrue(yaml.contains("best_buy_moments"));
        assertTrue(yaml.contains("127.0.0.1"));
        assertTrue(yaml.contains("300 seconds"));

        HttpResponse<String> response = get("/openapi.yaml");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("operationId: getFareHistory"));
        assertTrue(response.body().contains("operationId: getHealth"));
        assertTrue(response.body().contains("operationId: getAirports"));
        assertTrue(response.body().contains("operationId: getFareDepartures"));
        assertTrue(response.body().contains("operationId: postCollect"));
        assertTrue(response.body().contains("operationId: getCollectTimes"));
        assertTrue(response.body().contains("operationId: postImport"));
        assertTrue(response.body().contains("operationId: getCollections"));
        assertTrue(response.body().contains("operationId: getCollectionRows"));
        assertTrue(response.body().contains("operationId: deleteCollection"));
        assertTrue(response.body().contains("operationId: deleteFares"));
    }

    @Test
    void departuresReturnsDistinctStoredDatesForRoute() throws Exception {
        HttpResponse<String> response =
                get("/v1/fares/departures?origin=" + enc("poa") + "&destination=" + enc("lis"));
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(ORIGIN, body.get("origin").asText());
        assertEquals(DEST, body.get("destination").asText());
        JsonNode dates = body.get("departure_dates");
        assertEquals(3, dates.size());
        assertEquals(DEP_A, dates.get(0).asText());
        assertEquals(DEP_B, dates.get(1).asText());
        assertEquals(DEP_C, dates.get(2).asText());
    }

    @Test
    void departuresEmptyWhenRouteHasNoRows() throws Exception {
        HttpResponse<String> response = get("/v1/fares/departures?origin=XXX&destination=YYY");
        assertEquals(200, response.statusCode());
        JsonNode body = ApiJson.MAPPER.readTree(response.body());
        assertEquals(0, body.get("departure_dates").size());
    }

    @Test
    void departuresRequiresRoute() throws Exception {
        assertEquals(400, get("/v1/fares/departures").statusCode());
        assertEquals(400, get("/v1/fares/departures?origin=POA").statusCode());
    }

    @Test
    void airportsReturnsFullCatalog() throws Exception {
        HttpResponse<String> response = get("/v1/airports");
        assertEquals(200, response.statusCode());
        JsonNode airports = ApiJson.MAPPER.readTree(response.body()).get("airports");
        assertTrue(airports.isArray());
        assertTrue(airports.size() >= 3);
        assertEquals("Porto Alegre", cityOf(airports, "POA"));
        assertEquals("Lisbon", cityOf(airports, "LIS"));
        assertEquals("Porto", cityOf(airports, "OPO"));
    }

    @Test
    void airportsFilterIsCaseInsensitiveOnIataOrCity() throws Exception {
        JsonNode byCode = airports("lis");
        assertEquals("Lisbon", cityOf(byCode, "LIS"));

        JsonNode byCity = airports("Lisbon");
        assertEquals("Lisbon", cityOf(byCity, "LIS"));

        JsonNode byMixedCity = airports("LISBON");
        assertEquals("Lisbon", cityOf(byMixedCity, "LIS"));
    }

    private JsonNode airports(String query) throws Exception {
        HttpResponse<String> response = get("/v1/airports?q=" + enc(query));
        assertEquals(200, response.statusCode());
        JsonNode airports = ApiJson.MAPPER.readTree(response.body()).get("airports");
        assertTrue(airports.isArray());
        return airports;
    }

    private static String cityOf(JsonNode airports, String iata) {
        for (JsonNode airport : airports) {
            if (iata.equals(airport.get("iata").asText())) {
                return airport.get("city").asText();
            }
        }
        throw new AssertionError("missing airport " + iata + " in " + airports);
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

    private static void seedDatabase(Path db) throws Exception {
        try (Connection connection = Database.open(db)) {
            FarePointRepository repository = new FarePointRepository(connection);
            insert(
                    repository,
                    Instant.parse("2026-12-10T10:00:00Z"),
                    List.of(row(DEP_A, 2900), row(DEP_B, 3100), row(DEP_C, 2700)));
            insert(
                    repository,
                    Instant.parse("2026-12-10T18:00:00Z"),
                    List.of(row(DEP_A, 2800), row(DEP_B, 3050)));
            insert(
                    repository,
                    Instant.parse("2026-12-11T12:00:00Z"),
                    List.of(row(DEP_A, 2750), row(DEP_B, 3000), row(DEP_C, 2650)));
            insert(
                    repository,
                    Instant.parse("2026-12-12T09:00:00Z"),
                    List.of(row(DEP_A, 2850), row(DEP_B, 2950), row(DEP_C, 2800)));
        }
    }

    private static void insert(FarePointRepository repository, Instant collectedAt, List<FareRow> fares)
            throws Exception {
        repository.insertSnapshot(
                new Snapshot("1", collectedAt, ORIGIN, DEST, "one_way", "test-seed", "BRL", fares));
    }

    private static FareRow row(String departureDate, double price) {
        return new FareRow(departureDate, price);
    }
}
