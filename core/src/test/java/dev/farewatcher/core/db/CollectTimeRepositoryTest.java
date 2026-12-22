package dev.farewatcher.core.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CollectTimeRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void migrateCreatesCollectTimesAndKeepsEarlierTables() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath);
                Statement statement = connection.createStatement();
                ResultSet rs =
                        statement.executeQuery(
                                """
                                SELECT name FROM sqlite_master
                                WHERE type='table' AND name IN
                                  ('fare_points', 'airports', 'tracked_routes', 'collect_runs', 'collect_times')
                                ORDER BY name
                                """)) {
            assertTrue(rs.next());
            assertEquals("airports", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("collect_runs", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("collect_times", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("fare_points", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("tracked_routes", rs.getString(1));
        }
    }

    @Test
    void emptyStoreReturnsDefaultTimesWithoutWriting() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            CollectTimeRepository repository = new CollectTimeRepository(connection);
            assertEquals(CollectTimes.DEFAULTS, repository.listEffective());
            assertEquals(0, repository.savedCount());
        }
    }

    @Test
    void addAndRemoveSurviveReopen() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            CollectTimeRepository repository = new CollectTimeRepository(connection);
            assertEquals(CollectTimeRepository.AddResult.ADDED, repository.add("12:30"));
            assertEquals(List.of("10:00", "12:30", "16:00"), repository.listEffective());
            assertEquals(CollectTimeRepository.RemoveResult.REMOVED, repository.remove("10:00"));
            assertEquals(List.of("12:30", "16:00"), repository.listEffective());
        }
        try (Connection connection = Database.open(dbPath)) {
            CollectTimeRepository repository = new CollectTimeRepository(connection);
            assertEquals(List.of("12:30", "16:00"), repository.listEffective());
        }
    }

    @Test
    void rejectsDuplicateAndKeepsAtLeastOneTime() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            CollectTimeRepository repository = new CollectTimeRepository(connection);
            assertEquals(CollectTimeRepository.AddResult.DUPLICATE, repository.add("10:00"));
            assertEquals(0, repository.savedCount());
            assertEquals(CollectTimeRepository.RemoveResult.REMOVED, repository.remove("16:00"));
            assertEquals(List.of("10:00"), repository.listEffective());
            assertEquals(CollectTimeRepository.RemoveResult.LAST_TIME, repository.remove("10:00"));
            assertEquals(List.of("10:00"), repository.listEffective());
        }
    }

    @Test
    void remigrateDoesNotDropSavedTimes() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath)) {
            new CollectTimeRepository(connection).add("08:15");
            Database.migrate(connection);
            assertEquals(
                    List.of("08:15", "10:00", "16:00"),
                    new CollectTimeRepository(connection).listEffective());
        }
    }
}
