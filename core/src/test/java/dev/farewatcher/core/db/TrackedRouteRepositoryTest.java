package dev.farewatcher.core.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TrackedRouteRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void migrateCreatesTrackedRoutesAndKeepsAirportsAndFarePoints() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath);
                Statement statement = connection.createStatement();
                ResultSet rs =
                        statement.executeQuery(
                                """
                                SELECT name FROM sqlite_master
                                WHERE type='table' AND name IN ('fare_points', 'airports', 'tracked_routes')
                                ORDER BY name
                                """)) {
            assertTrue(rs.next());
            assertEquals("airports", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("fare_points", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("tracked_routes", rs.getString(1));
            assertFalse(rs.next());
        }
    }

    @Test
    void saveAndLoadSurvivesReopen() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        TrackedRoute saved;
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            saved = repository.save("POA", "LIS", "2027-09-10", "2027-09-17");
            assertTrue(saved.id() > 0);
            assertEquals("POA", saved.origin());
            assertEquals("LIS", saved.destination());
            assertEquals("2027-09-10", saved.fromDate());
            assertEquals("2027-09-17", saved.toDate());
            assertFalse(saved.createdAt().isBlank());
        }

        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            List<TrackedRoute> routes = repository.list();
            assertEquals(1, routes.size());
            TrackedRoute loaded = routes.get(0);
            assertEquals(saved.id(), loaded.id());
            assertEquals(saved.origin(), loaded.origin());
            assertEquals(saved.destination(), loaded.destination());
            assertEquals(saved.fromDate(), loaded.fromDate());
            assertEquals(saved.toDate(), loaded.toDate());
            assertEquals(saved.createdAt(), loaded.createdAt());
            Optional<TrackedRoute> byId = repository.find(saved.id());
            assertTrue(byId.isPresent());
            assertEquals(saved.fromDate(), byId.get().fromDate());
            assertEquals(saved.toDate(), byId.get().toDate());
        }
    }

    @Test
    void remigrateDoesNotDuplicateRows() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            repository.save("POA", "LIS", "2027-09-10", "2027-09-17");
            Database.migrate(connection);
            assertEquals(1, repository.count());
            Database.migrate(connection);
            assertEquals(1, repository.count());
        }

        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            assertEquals(1, repository.count());
            TrackedRoute loaded = repository.list().get(0);
            assertEquals("POA", loaded.origin());
            assertEquals("LIS", loaded.destination());
            assertEquals("2027-09-10", loaded.fromDate());
            assertEquals("2027-09-17", loaded.toDate());
        }
    }

    @Test
    void samePairMayBeSavedWithDifferentWindows() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            TrackedRoute first = repository.save("POA", "LIS", "2027-09-10", "2027-09-17");
            TrackedRoute second = repository.save("POA", "LIS", "2027-10-01", "2027-10-15");
            List<TrackedRoute> routes = repository.list();
            assertEquals(2, routes.size());
            assertEquals(first.id(), routes.get(0).id());
            assertEquals("2027-09-10", routes.get(0).fromDate());
            assertEquals("2027-09-17", routes.get(0).toDate());
            assertEquals(second.id(), routes.get(1).id());
            assertEquals("2027-10-01", routes.get(1).fromDate());
            assertEquals("2027-10-15", routes.get(1).toDate());
        }
    }

    @Test
    void storedWindowStaysOnRegisteredDates() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            TrackedRoute saved = repository.save("GRU", "OPO", "2027-11-01", "2027-11-20");
            Database.migrate(connection);
            TrackedRoute loaded = repository.find(saved.id()).orElseThrow();
            assertEquals("2027-11-01", loaded.fromDate());
            assertEquals("2027-11-20", loaded.toDate());
        }
    }

    @Test
    void deleteRemovesOnlyThatRegistration() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            TrackedRoute first = repository.save("POA", "LIS", "2027-09-10", "2027-09-17");
            TrackedRoute second = repository.save("GRU", "OPO", "2027-11-01", "2027-11-20");
            CollectRunRepository runs = new CollectRunRepository(connection);
            runs.save(
                    "POA",
                    "LIS",
                    "2027-09-10",
                    "2027-09-17",
                    CollectRunRepository.TRIGGER_MANUAL,
                    CollectRunRepository.STATUS_IMPORTED,
                    "2026-12-22T13:00:00Z",
                    "2026-12-22T13:00:05Z",
                    "2026-12-15T14:30:00Z",
                    null,
                    "kept log");

            assertTrue(repository.delete(first.id()));
            assertTrue(repository.find(first.id()).isEmpty());
            assertEquals(1, repository.count());
            assertEquals(second.id(), repository.list().get(0).id());
            assertEquals(1, runs.count());
            assertEquals(
                    "kept log",
                    runs.listForRoute("POA", "LIS", "2027-09-10", "2027-09-17").get(0).scraperLog());
            assertFalse(repository.delete(first.id()));
            assertEquals(1, repository.count());
        }
    }

    @Test
    void emptyStoreListsNoRoutes() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository repository = new TrackedRouteRepository(connection);
            assertTrue(repository.list().isEmpty());
            assertEquals(0, repository.count());
            assertTrue(repository.find(1).isEmpty());
        }
    }
}
