package dev.farewatcher.core.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AirportCatalogTest {

    @TempDir
    Path tempDir;

    @Test
    void migrateCreatesAirportsTableWithIataAndCity() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath);
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(
                        "SELECT sql FROM sqlite_master WHERE type='table' AND name='airports'")) {
            assertTrue(rs.next(), "airports table should exist");
            String ddl = rs.getString(1).toLowerCase();
            assertTrue(ddl.contains("iata"), ddl);
            assertTrue(ddl.contains("primary key"), ddl);
            assertTrue(ddl.contains("city"), ddl);
            assertTrue(ddl.contains("not null"), ddl);
        }
    }

    @Test
    void seedIncludesRequiredAirportsAndMatchesCheckedInList() throws Exception {
        List<AirportCatalog.Airport> seed = AirportCatalog.loadSeed();
        Set<String> seedCodes = new HashSet<>();
        for (AirportCatalog.Airport airport : seed) {
            seedCodes.add(airport.iata());
        }
        assertTrue(seedCodes.contains("POA"), "seed must include POA");
        assertTrue(seedCodes.contains("LIS"), "seed must include LIS");
        assertTrue(seedCodes.contains("OPO"), "seed must include OPO");

        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            assertEquals("Porto Alegre", cityOf(connection, "POA"));
            assertEquals("Lisbon", cityOf(connection, "LIS"));
            assertEquals("Porto", cityOf(connection, "OPO"));
            assertEquals(seed.size(), countAirports(connection));
        }
    }

    @Test
    void reopenDoesNotDuplicateSeed() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        int firstCount;
        try (Connection connection = Database.open(dbPath)) {
            firstCount = countAirports(connection);
            assertEquals(AirportCatalog.loadSeed().size(), firstCount);
            Database.migrate(connection);
            assertEquals(firstCount, countAirports(connection), "second migrate must stay idempotent");
        }

        try (Connection connection = Database.open(dbPath)) {
            assertEquals(firstCount, countAirports(connection), "re-open must not duplicate seed");
            assertEquals("Porto Alegre", cityOf(connection, "POA"));
            assertEquals("Lisbon", cityOf(connection, "LIS"));
            assertEquals("Porto", cityOf(connection, "OPO"));
        }
    }

    private static int countAirports(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM airports")) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    private static String cityOf(Connection connection, String iata) throws Exception {
        try (var statement = connection.prepareStatement("SELECT city FROM airports WHERE iata = ?")) {
            statement.setString(1, iata);
            try (ResultSet rs = statement.executeQuery()) {
                assertTrue(rs.next(), "missing airport " + iata);
                return rs.getString(1);
            }
        }
    }
}
