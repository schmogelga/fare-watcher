package dev.farewatcher.core.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CollectTimeRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void migrateCreatesPerTrackingTimesAndKeepsEarlierTables() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath);
                Statement statement = connection.createStatement();
                ResultSet rs =
                        statement.executeQuery(
                                """
                                SELECT name FROM sqlite_master
                                WHERE type='table' AND name IN
                                  ('fare_points', 'airports', 'tracked_routes', 'collect_runs',
                                   'tracked_route_times', 'collect_times')
                                ORDER BY name
                                """)) {
            assertTrue(rs.next());
            assertEquals("airports", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("collect_runs", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("fare_points", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("tracked_route_times", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("tracked_routes", rs.getString(1));
            assertFalse(rs.next());
        }
    }

    @Test
    void newTrackingStartsWithDefaultTimes() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRoute route =
                    new TrackedRouteRepository(connection).save("POA", "LIS", "2027-09-10", "2027-09-17");
            assertEquals(CollectTimes.DEFAULTS, new CollectTimeRepository(connection).list(route.id()));
        }
    }

    @Test
    void addEditAndRemoveSurviveReopen() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        long id;
        try (Connection connection = Database.open(dbPath)) {
            id = new TrackedRouteRepository(connection).save("POA", "LIS", "2027-09-10", "2027-09-17").id();
            CollectTimeRepository repository = new CollectTimeRepository(connection);
            assertEquals(CollectTimeRepository.AddResult.ADDED, repository.add(id, "12:30"));
            assertEquals(List.of("10:00", "12:30", "16:00"), repository.list(id));
            assertEquals(CollectTimeRepository.EditResult.EDITED, repository.edit(id, "12:30", "13:15"));
            assertEquals(List.of("10:00", "13:15", "16:00"), repository.list(id));
            assertEquals(CollectTimeRepository.RemoveResult.REMOVED, repository.remove(id, "10:00"));
            assertEquals(List.of("13:15", "16:00"), repository.list(id));
        }
        try (Connection connection = Database.open(dbPath)) {
            assertEquals(List.of("13:15", "16:00"), new CollectTimeRepository(connection).list(id));
        }
    }

    @Test
    void rejectsDuplicateAndKeepsAtLeastOneTime() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            long id =
                    new TrackedRouteRepository(connection).save("POA", "LIS", "2027-09-10", "2027-09-17").id();
            CollectTimeRepository repository = new CollectTimeRepository(connection);
            assertEquals(CollectTimeRepository.AddResult.DUPLICATE, repository.add(id, "10:00"));
            assertEquals(CollectTimeRepository.RemoveResult.REMOVED, repository.remove(id, "16:00"));
            assertEquals(List.of("10:00"), repository.list(id));
            assertEquals(CollectTimeRepository.RemoveResult.LAST_TIME, repository.remove(id, "10:00"));
            assertEquals(List.of("10:00"), repository.list(id));
            assertEquals(CollectTimeRepository.EditResult.EDITED, repository.edit(id, "10:00", "10:00"));
            repository.add(id, "16:00");
            assertEquals(CollectTimeRepository.EditResult.DUPLICATE, repository.edit(id, "10:00", "16:00"));
        }
    }

    @Test
    void twoTrackingsKeepIndependentTimes() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository routes = new TrackedRouteRepository(connection);
            long first = routes.save("POA", "LIS", "2027-09-10", "2027-09-17").id();
            long second = routes.save("GRU", "OPO", "2027-11-01", "2027-11-20").id();
            CollectTimeRepository times = new CollectTimeRepository(connection);
            times.add(first, "12:30");
            assertEquals(List.of("10:00", "12:30", "16:00"), times.list(first));
            assertEquals(CollectTimes.DEFAULTS, times.list(second));
        }
    }

    @Test
    void existingTrackingsInheritSavedSharedTimes() throws Exception {
        Path dbPath = tempDir.resolve("legacy.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
                Statement statement = connection.createStatement()) {
            statement.execute(Schema.TRACKED_ROUTES);
            statement.execute(Schema.LEGACY_COLLECT_TIMES);
            statement.execute(
                    """
                    INSERT INTO tracked_routes (origin, destination, from_date, to_date, created_at)
                    VALUES ('POA', 'LIS', '2027-09-10', '2027-09-17', '2026-12-22T13:00:00Z')
                    """);
            statement.execute("INSERT INTO collect_times (time) VALUES ('08:15')");
            statement.execute("INSERT INTO collect_times (time) VALUES ('12:30')");
        }
        try (Connection connection = Database.open(dbPath)) {
            TrackedRoute route = new TrackedRouteRepository(connection).list().get(0);
            assertEquals(List.of("08:15", "12:30"), new CollectTimeRepository(connection).list(route.id()));
            TrackedRoute created =
                    new TrackedRouteRepository(connection).save("GRU", "OPO", "2027-11-01", "2027-11-20");
            assertEquals(
                    CollectTimes.DEFAULTS, new CollectTimeRepository(connection).list(created.id()));
        }
    }

    @Test
    void unsavedSharedListGivesExistingTrackingsTheDefaults() throws Exception {
        Path dbPath = tempDir.resolve("legacy-defaults.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
                Statement statement = connection.createStatement()) {
            statement.execute(Schema.TRACKED_ROUTES);
            statement.execute(Schema.LEGACY_COLLECT_TIMES);
            statement.execute(
                    """
                    INSERT INTO tracked_routes (origin, destination, from_date, to_date, created_at)
                    VALUES ('POA', 'LIS', '2027-09-10', '2027-09-17', '2026-12-22T13:00:00Z')
                    """);
        }
        try (Connection connection = Database.open(dbPath)) {
            TrackedRoute route = new TrackedRouteRepository(connection).list().get(0);
            assertEquals(CollectTimes.DEFAULTS, new CollectTimeRepository(connection).list(route.id()));
        }
    }

    @Test
    void remigrateDoesNotDropSavedTimes() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            long id =
                    new TrackedRouteRepository(connection).save("POA", "LIS", "2027-09-10", "2027-09-17").id();
            new CollectTimeRepository(connection).add(id, "08:15");
            Database.migrate(connection);
            assertEquals(
                    List.of("08:15", "10:00", "16:00"),
                    new CollectTimeRepository(connection).list(id));
        }
    }

    @Test
    void deleteTrackingRemovesItsTimes() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            TrackedRouteRepository routes = new TrackedRouteRepository(connection);
            long id = routes.save("POA", "LIS", "2027-09-10", "2027-09-17").id();
            assertTrue(routes.delete(id));
            assertTrue(new CollectTimeRepository(connection).list(id).isEmpty());
        }
    }
}
