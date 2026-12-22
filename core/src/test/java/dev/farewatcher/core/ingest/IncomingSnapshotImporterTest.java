package dev.farewatcher.core.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.farewatcher.core.db.Database;

class IncomingSnapshotImporterTest {

    @TempDir
    Path tempDir;

    @Test
    void emptyIncomingFolderImportsZeroFiles() throws Exception {
        Layout layout = Layout.create(tempDir);
        try (Connection connection = Database.open(layout.db)) {
            IncomingSnapshotImporter importer = importer(connection, layout);

            IncomingImportResult result = importer.importAll();

            assertEquals(0, result.importedFiles());
            assertEquals(0, result.insertedRows());
            assertEquals(0, result.quarantinedFiles());
            assertEquals(0, countFiles(layout.processed));
            assertEquals(0, countFiles(layout.quarantine));
        }
    }

    @Test
    void missingIncomingFolderIsEmptySuccess() throws Exception {
        Layout layout = Layout.create(tempDir);
        Files.delete(layout.incoming);
        try (Connection connection = Database.open(layout.db)) {
            IncomingSnapshotImporter importer = importer(connection, layout);

            IncomingImportResult result = importer.importAll();

            assertEquals(new IncomingImportResult(0, 0, 0), result);
        }
    }

    @Test
    void importsEveryJsonSnapshotAndQuarantinesInvalidFiles() throws Exception {
        Layout layout = Layout.create(tempDir);
        copyFixture("snapshot-v1-valid.json", layout.incoming, "valid-a.json");
        copyFixture("snapshot-v1-invalid-missing-currency.json", layout.incoming, "invalid.json");
        Files.writeString(layout.incoming.resolve(".gitkeep"), "");
        Files.writeString(layout.incoming.resolve("notes.txt"), "ignore me");
        Path keptProcessed = layout.processed.resolve("already-processed.json");
        Path keptQuarantine = layout.quarantine.resolve("already-quarantined.json");
        Files.writeString(keptProcessed, "{}");
        Files.writeString(keptQuarantine, "{}");

        try (Connection connection = Database.open(layout.db)) {
            FarePointRepository repository = new FarePointRepository(connection);
            IncomingSnapshotImporter importer = importer(connection, layout);

            IncomingImportResult result = importer.importAll();

            assertEquals(1, result.importedFiles());
            assertEquals(3, result.insertedRows());
            assertEquals(1, result.quarantinedFiles());
            assertEquals(3, repository.count());
            assertFalse(Files.exists(layout.incoming.resolve("valid-a.json")));
            assertFalse(Files.exists(layout.incoming.resolve("invalid.json")));
            assertTrue(Files.exists(layout.incoming.resolve(".gitkeep")));
            assertTrue(Files.exists(layout.incoming.resolve("notes.txt")));
            assertTrue(Files.exists(layout.processed.resolve("valid-a.json")));
            assertTrue(Files.exists(layout.quarantine.resolve("invalid.json")));
            assertTrue(Files.exists(keptProcessed), "processed files must stay in place");
            assertTrue(Files.exists(keptQuarantine), "quarantine files must stay in place");
        }
    }

    @Test
    void reimportSameSnapshotIsIdempotent() throws Exception {
        Layout layout = Layout.create(tempDir);
        copyFixture("snapshot-v1-valid.json", layout.incoming, "first.json");

        try (Connection connection = Database.open(layout.db)) {
            FarePointRepository repository = new FarePointRepository(connection);
            IncomingSnapshotImporter importer = importer(connection, layout);

            IncomingImportResult first = importer.importAll();
            assertEquals(1, first.importedFiles());
            assertEquals(3, first.insertedRows());
            assertEquals(3, repository.count());

            copyFixture("snapshot-v1-valid.json", layout.incoming, "second.json");
            IncomingImportResult second = importer.importAll();

            assertEquals(1, second.importedFiles());
            assertEquals(0, second.insertedRows(), "re-import must not duplicate points");
            assertEquals(0, second.quarantinedFiles());
            assertEquals(3, repository.count());
            assertEquals(2, countFiles(layout.processed));
            assertEquals(0, countJson(layout.incoming));
        }
    }

    private static IncomingSnapshotImporter importer(Connection connection, Layout layout) {
        return new IncomingSnapshotImporter(
                connection, layout.incoming, layout.processed, layout.quarantine);
    }

    private static Path copyFixture(String name, Path incomingDir, String fileName) throws IOException {
        Path target = incomingDir.resolve(fileName);
        try (InputStream stream =
                IncomingSnapshotImporterTest.class.getResourceAsStream("/fixtures/" + name)) {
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

    private static long countJson(Path dir) throws IOException {
        try (var stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(IncomingSnapshotImporter::isJsonSnapshot)
                    .count();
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
