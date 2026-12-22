package dev.farewatcher.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;

import dev.farewatcher.core.db.Database;
import dev.farewatcher.core.ingest.FarePointRepository;
import dev.farewatcher.core.snapshot.FareRow;
import dev.farewatcher.core.snapshot.Snapshot;

/**
 * R3 delete-slice acceptance tests against two routes and two {@code collected_at} values.
 */
class CollectionsDeleteApiTest {

    private static final String T1 = "2026-12-10T10:00:00Z";
    private static final String T2 = "2026-12-11T12:00:00Z";
    private static final String T3 = "2026-12-12T09:00:00Z";

    @TempDir
    Path tempDir;

    private Path incomingDir;
    private Path processedDir;
    private Path quarantineDir;
    private Path incomingFile;
    private Path processedFile;
    private Path quarantineFile;
    private ApiServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        incomingDir = tempDir.resolve("incoming");
        processedDir = tempDir.resolve("processed");
        quarantineDir = tempDir.resolve("quarantine");
        Files.createDirectories(incomingDir);
        Files.createDirectories(processedDir);
        Files.createDirectories(quarantineDir);
        incomingFile = incomingDir.resolve("keep-incoming.json");
        processedFile = processedDir.resolve("keep-processed.json");
        quarantineFile = quarantineDir.resolve("keep-quarantine.json");
        Files.writeString(incomingFile, "{\"keep\":true}");
        Files.writeString(processedFile, "{\"keep\":true}");
        Files.writeString(quarantineFile, "{\"keep\":true}");

        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            FarePointRepository repository = new FarePointRepository(connection);
            insert(
                    repository,
                    Instant.parse(T1),
                    "POA",
                    "LIS",
                    "test-seed",
                    List.of(row("2027-09-10", 2900), row("2027-09-17", 3100)));
            insert(
                    repository,
                    Instant.parse(T2),
                    "POA",
                    "LIS",
                    "test-seed",
                    List.of(row("2027-09-10", 2750), row("2027-09-17", 3000), row("2027-10-01", 2650)));
            insert(
                    repository,
                    Instant.parse(T3),
                    "OPO",
                    "GRU",
                    "playwright-generic",
                    List.of(row("2027-09-10", 1750), row("2027-10-01", 1800)));
        }

        ApiConfig config =
                new ApiConfig(
                        ApiConfig.DEFAULT_HOST,
                        0,
                        dbPath,
                        new CollectSettings(
                                Path.of("node"),
                                Path.of("unused-scraper.js"),
                                incomingDir,
                                processedDir,
                                quarantineDir));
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
    void deleteCollectionRemovesOnlyThatIdentity() throws Exception {
        int airportsBefore = airportCount();

        HttpResponse<String> deleted = delete(collectionPath("test-seed", "POA", "LIS", "one_way", T1));
        assertEquals(200, deleted.statusCode());
        assertEquals(2, deletedRows(deleted));

        JsonNode collections = collections(get("/v1/collections"));
        assertEquals(2, collections.size());
        assertEquals(T3, collections.get(0).get("collected_at").asText());
        assertEquals(T2, collections.get(1).get("collected_at").asText());

        JsonNode remainingRows =
                ApiJson.MAPPER.readTree(
                        get(rowsPath("test-seed", "POA", "LIS", "one_way", T2)).body());
        assertEquals(3, remainingRows.get("rows").size());
        JsonNode gone =
                ApiJson.MAPPER.readTree(
                        get(rowsPath("test-seed", "POA", "LIS", "one_way", T1)).body());
        assertEquals(0, gone.get("rows").size());

        JsonNode dates = ApiJson.MAPPER.readTree(get("/v1/fares/departures?origin=POA&destination=LIS").body());
        assertEquals(3, dates.get("departure_dates").size());

        JsonNode history =
                ApiJson.MAPPER.readTree(
                        get("/v1/fares/history?origin=POA&destination=LIS&departure_date=2027-09-10")
                                .body());
        assertEquals(1, history.get("series").size());
        assertEquals(2750.0, history.get("series").get(0).get("min_price").asDouble());

        assertEquals(airportsBefore, airportCount());
        assertSnapshotFilesUntouched();
    }

    @Test
    void deleteRouteRemovesOnlyThatRoute() throws Exception {
        int airportsBefore = airportCount();

        HttpResponse<String> deleted = delete("/v1/fares?origin=poa&destination=lis");
        assertEquals(200, deleted.statusCode());
        assertEquals(5, deletedRows(deleted));

        JsonNode collections = collections(get("/v1/collections"));
        assertEquals(1, collections.size());
        assertEquals("OPO", collections.get(0).get("origin").asText());
        assertEquals("GRU", collections.get(0).get("destination").asText());

        JsonNode poaDates =
                ApiJson.MAPPER.readTree(get("/v1/fares/departures?origin=POA&destination=LIS").body());
        assertEquals(0, poaDates.get("departure_dates").size());
        JsonNode opoDates =
                ApiJson.MAPPER.readTree(get("/v1/fares/departures?origin=OPO&destination=GRU").body());
        assertEquals(2, opoDates.get("departure_dates").size());

        JsonNode history =
                ApiJson.MAPPER.readTree(
                        get("/v1/fares/history?origin=POA&destination=LIS&departure_date=2027-09-10")
                                .body());
        assertEquals(0, history.get("series").size());
        JsonNode otherHistory =
                ApiJson.MAPPER.readTree(
                        get("/v1/fares/history?origin=OPO&destination=GRU&departure_date=2027-09-10")
                                .body());
        assertEquals(1, otherHistory.get("series").size());

        assertEquals(airportsBefore, airportCount());
        assertSnapshotFilesUntouched();
    }

    @Test
    void deleteAllFaresLeavesAirports() throws Exception {
        int airportsBefore = airportCount();
        assertTrue(airportsBefore > 0);

        HttpResponse<String> deleted = delete("/v1/fares");
        assertEquals(200, deleted.statusCode());
        assertEquals(7, deletedRows(deleted));

        assertEquals(0, collections(get("/v1/collections")).size());
        JsonNode dates = ApiJson.MAPPER.readTree(get("/v1/fares/departures?origin=POA&destination=LIS").body());
        assertEquals(0, dates.get("departure_dates").size());
        JsonNode history =
                ApiJson.MAPPER.readTree(
                        get("/v1/fares/history?origin=OPO&destination=GRU&departure_date=2027-09-10")
                                .body());
        assertEquals(0, history.get("series").size());

        assertEquals(airportsBefore, airportCount());
        JsonNode airports = ApiJson.MAPPER.readTree(get("/v1/airports").body()).get("airports");
        assertEquals("Lisbon", cityOf(airports, "LIS"));
        assertSnapshotFilesUntouched();
    }

    @Test
    void incompleteIdentityOrHalfRouteIsBadRequest() throws Exception {
        assertEquals(400, delete("/v1/collections").statusCode());
        assertEquals(400, delete("/v1/collections?origin=POA&destination=LIS").statusCode());
        assertEquals(400, delete("/v1/fares?origin=POA").statusCode());
        assertEquals(400, delete("/v1/fares?destination=LIS").statusCode());
        assertEquals(3, collections(get("/v1/collections")).size());
    }

    @Test
    void repeatDeleteReturnsZero() throws Exception {
        assertEquals(2, deletedRows(delete(collectionPath("test-seed", "POA", "LIS", "one_way", T1))));
        HttpResponse<String> again = delete(collectionPath("test-seed", "POA", "LIS", "one_way", T1));
        assertEquals(200, again.statusCode());
        assertEquals(0, deletedRows(again));

        assertEquals(3, deletedRows(delete("/v1/fares?origin=POA&destination=LIS")));
        HttpResponse<String> routeAgain = delete("/v1/fares?origin=POA&destination=LIS");
        assertEquals(200, routeAgain.statusCode());
        assertEquals(0, deletedRows(routeAgain));

        assertEquals(2, deletedRows(delete("/v1/fares")));
        HttpResponse<String> allAgain = delete("/v1/fares");
        assertEquals(200, allAgain.statusCode());
        assertEquals(0, deletedRows(allAgain));
        assertSnapshotFilesUntouched();
    }

    private void assertSnapshotFilesUntouched() throws Exception {
        assertTrue(Files.isRegularFile(incomingFile));
        assertTrue(Files.isRegularFile(processedFile));
        assertTrue(Files.isRegularFile(quarantineFile));
        assertEquals("{\"keep\":true}", Files.readString(incomingFile));
        assertEquals("{\"keep\":true}", Files.readString(processedFile));
        assertEquals("{\"keep\":true}", Files.readString(quarantineFile));
        try (var incoming = Files.list(incomingDir);
                var processed = Files.list(processedDir);
                var quarantine = Files.list(quarantineDir)) {
            assertEquals(1, incoming.count());
            assertEquals(1, processed.count());
            assertEquals(1, quarantine.count());
        }
    }

    private int airportCount() throws Exception {
        return ApiJson.MAPPER.readTree(get("/v1/airports").body()).get("airports").size();
    }

    private static int deletedRows(HttpResponse<String> response) throws Exception {
        return ApiJson.MAPPER.readTree(response.body()).get("deleted_rows").asInt();
    }

    private JsonNode collections(HttpResponse<String> response) throws Exception {
        assertEquals(200, response.statusCode());
        return ApiJson.MAPPER.readTree(response.body()).get("collections");
    }

    private static String cityOf(JsonNode airports, String iata) {
        for (JsonNode airport : airports) {
            if (iata.equals(airport.get("iata").asText())) {
                return airport.get("city").asText();
            }
        }
        throw new AssertionError("missing airport " + iata);
    }

    private static String collectionPath(
            String source, String origin, String destination, String tripType, String collectedAt) {
        return "/v1/collections?source="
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

    private HttpResponse<String> get(String pathAndQuery) throws Exception {
        return send("GET", pathAndQuery);
    }

    private HttpResponse<String> delete(String pathAndQuery) throws Exception {
        return send("DELETE", pathAndQuery);
    }

    private HttpResponse<String> send(String method, String pathAndQuery) throws Exception {
        URI uri =
                URI.create(
                        "http://"
                                + server.boundAddress().getHostString()
                                + ":"
                                + server.boundPort()
                                + pathAndQuery);
        HttpRequest request = HttpRequest.newBuilder(uri).method(method, HttpRequest.BodyPublishers.noBody()).build();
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
