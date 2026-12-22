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

class CollectRunRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void migrateCreatesCollectRunsAndKeepsEarlierTables() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath);
                Statement statement = connection.createStatement();
                ResultSet rs =
                        statement.executeQuery(
                                """
                                SELECT name FROM sqlite_master
                                WHERE type='table' AND name IN
                                  ('fare_points', 'airports', 'tracked_routes', 'collect_runs')
                                ORDER BY name
                                """)) {
            assertTrue(rs.next());
            assertEquals("airports", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("collect_runs", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("fare_points", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("tracked_routes", rs.getString(1));
        }
    }

    @Test
    void saveAndLoadSurvivesReopen() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        CollectRun saved;
        try (Connection connection = Database.open(dbPath)) {
            CollectRunRepository repository = new CollectRunRepository(connection);
            saved =
                    repository.save(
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
                            "POA-LIS opened the page");
        }

        try (Connection connection = Database.open(dbPath)) {
            CollectRunRepository repository = new CollectRunRepository(connection);
            List<CollectRun> runs =
                    repository.listForRoute("POA", "LIS", "2027-09-10", "2027-09-17");
            assertEquals(1, runs.size());
            assertEquals(saved.id(), runs.get(0).id());
            assertEquals("POA-LIS opened the page", runs.get(0).scraperLog());
            Database.migrate(connection);
            assertEquals(1, repository.count());
        }
    }
}
