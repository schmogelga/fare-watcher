package dev.farewatcher.core.ingest;

import dev.farewatcher.core.snapshot.Snapshot;
import dev.farewatcher.core.snapshot.SnapshotParser;
import dev.farewatcher.core.snapshot.SnapshotValidationException;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Validates a snapshot file, inserts raw fare points, then relocates the file.
 *
 * <p>Valid → {@code processedDir}; invalid → {@code quarantineDir} with no DB writes.
 */
public final class SnapshotImporter {

    private final Connection connection;
    private final Path processedDir;
    private final Path quarantineDir;
    private final FarePointRepository repository;

    public SnapshotImporter(Connection connection, Path processedDir, Path quarantineDir) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.processedDir = Objects.requireNonNull(processedDir, "processedDir");
        this.quarantineDir = Objects.requireNonNull(quarantineDir, "quarantineDir");
        this.repository = new FarePointRepository(connection);
    }

    public ImportResult importFile(Path snapshotFile) throws IOException, SQLException {
        Objects.requireNonNull(snapshotFile, "snapshotFile");
        if (!Files.isRegularFile(snapshotFile)) {
            throw new IOException("Snapshot file not found: " + snapshotFile);
        }

        Files.createDirectories(processedDir);
        Files.createDirectories(quarantineDir);

        final Snapshot snapshot;
        try {
            snapshot = SnapshotParser.parse(snapshotFile);
        } catch (SnapshotValidationException e) {
            Path quarantined = moveTo(snapshotFile, quarantineDir);
            return ImportResult.quarantined(snapshotFile, quarantined, e.errors());
        }

        boolean previousAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            int inserted = repository.insertSnapshot(snapshot);
            Path processed = moveTo(snapshotFile, processedDir);
            connection.commit();
            return ImportResult.imported(snapshotFile, processed, inserted);
        } catch (IOException | SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(previousAutoCommit);
        }
    }

    private static Path moveTo(Path source, Path targetDir) throws IOException {
        Path target = uniqueTarget(targetDir, source.getFileName().toString());
        try {
            return Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            return Files.move(source, target);
        }
    }

    private static Path uniqueTarget(Path targetDir, String fileName) {
        Path candidate = targetDir.resolve(fileName);
        if (!Files.exists(candidate)) {
            return candidate;
        }
        String base;
        String extension;
        int dot = fileName.lastIndexOf('.');
        if (dot > 0) {
            base = fileName.substring(0, dot);
            extension = fileName.substring(dot);
        } else {
            base = fileName;
            extension = "";
        }
        int n = 1;
        do {
            candidate = targetDir.resolve(base + "-" + n + extension);
            n++;
        } while (Files.exists(candidate));
        return candidate;
    }
}
