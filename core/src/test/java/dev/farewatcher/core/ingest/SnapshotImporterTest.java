package dev.farewatcher.core.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.farewatcher.core.db.Database;

class SnapshotImporterTest {

    @TempDir
    Path tempDir;

    @Test
    void schemaCreatesIdempotentFarePointsTable() throws Exception {
        Path dbPath = tempDir.resolve("fare-watcher.db");
        try (Connection connection = Database.open(dbPath);
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(
                        "SELECT sql FROM sqlite_master WHERE type='table' AND name='fare_points'")) {
            assertTrue(rs.next(), "fare_points table should exist");
            String ddl = rs.getString(1).toLowerCase();
            assertTrue(ddl.contains("unique"), "expected UNIQUE idempotent key in DDL: " + ddl);
            assertTrue(ddl.contains("collected_at"), ddl);
            assertTrue(ddl.contains("departure_date"), ddl);
        }
    }

    @Test
    void validSnapshotInsertsRowsAndMovesToProcessed() throws Exception {
        Layout layout = Layout.create(tempDir);
        Path incomingFile = copyFixture("snapshot-v1-valid.json", layout.incoming);

        try (Connection connection = Database.open(layout.db)) {
            FarePointRepository repository = new FarePointRepository(connection);
            SnapshotImporter importer =
                    new SnapshotImporter(connection, layout.processed, layout.quarantine);

            ImportResult result = importer.importFile(incomingFile);

            assertEquals(ImportResult.Status.IMPORTED, result.status());
            assertEquals(3, result.insertedRows());
            assertEquals(3, repository.count());
            assertFalse(Files.exists(incomingFile), "file should leave incoming/");
            assertTrue(Files.exists(result.destinationFile()));
            assertTrue(result.destinationFile().startsWith(layout.processed));
            assertEquals(0, countFiles(layout.quarantine));
        }
    }

    @Test
    void reimportSameSnapshotIsIdempotent() throws Exception {
        Layout layout = Layout.create(tempDir);
        Path first = copyFixture("snapshot-v1-valid.json", layout.incoming);

        try (Connection connection = Database.open(layout.db)) {
            FarePointRepository repository = new FarePointRepository(connection);
            SnapshotImporter importer =
                    new SnapshotImporter(connection, layout.processed, layout.quarantine);

            ImportResult firstResult = importer.importFile(first);
            assertEquals(3, firstResult.insertedRows());
            assertEquals(3, repository.count());

            Path second = copyFixture("snapshot-v1-valid.json", layout.incoming);
            ImportResult secondResult = importer.importFile(second);

            assertEquals(ImportResult.Status.IMPORTED, secondResult.status());
            assertEquals(0, secondResult.insertedRows(), "re-import must not duplicate points");
            assertEquals(3, repository.count());
            assertFalse(Files.exists(second));
            assertTrue(Files.exists(secondResult.destinationFile()));
            assertEquals(2, countFiles(layout.processed));
        }
    }

    @Test
    void invalidSnapshotGoesToQuarantineWithoutInsert() throws Exception {
        Layout layout = Layout.create(tempDir);
        Path incomingFile = copyFixture("snapshot-v1-invalid-missing-currency.json", layout.incoming);

        try (Connection connection = Database.open(layout.db)) {
            FarePointRepository repository = new FarePointRepository(connection);
            SnapshotImporter importer =
                    new SnapshotImporter(connection, layout.processed, layout.quarantine);

            ImportResult result = importer.importFile(incomingFile);

            assertEquals(ImportResult.Status.QUARANTINED, result.status());
            assertEquals(0, result.insertedRows());
            assertEquals(0, repository.count(), "DB must stay empty on invalid import");
            assertFalse(Files.exists(incomingFile));
            assertTrue(Files.exists(result.destinationFile()));
            assertTrue(result.destinationFile().startsWith(layout.quarantine));
            assertEquals(0, countFiles(layout.processed));
            assertTrue(result.errors().stream().anyMatch(e -> e.contains("currency")));
        }
    }

    private static Path copyFixture(String name, Path incomingDir) throws IOException {
        Path target = incomingDir.resolve(name);
        try (InputStream stream = SnapshotImporterTest.class.getResourceAsStream("/fixtures/" + name)) {
            if (stream == null) {
                throw new IllegalStateException("Missing test fixture on classpath: /fixtures/" + name);
            }
            Files.copy(stream, target);
        }
        return target;
    }

    private static long countFiles(Path dir) throws IOException {
        try (var stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile).count();
        }
    }

    private record Layout(Path db, Path incoming, Path processed, Path quarantine) {
        static Layout create(Path root) throws IOException {
            Path incoming = root.resolve("snapshots/incoming");
            Path processed = root.resolve("snapshots/processed");
            Path quarantine = root.resolve("snapshots/quarantine");
            Files.createDirectories(incoming);
            Files.createDirectories(processed);
            Files.createDirectories(quarantine);
            return new Layout(root.resolve("fare-watcher.db"), incoming, processed, quarantine);
        }
    }
}
