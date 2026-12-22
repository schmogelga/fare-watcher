package dev.farewatcher.core.ingest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Imports every JSON snapshot file currently in {@code incomingDir} with the same rules as
 * the CLI {@code import} command.
 *
 * <p>Valid files move to {@code processedDir}; invalid files move to {@code quarantineDir}.
 * Re-import stays idempotent. An empty or missing incoming folder is a successful import of
 * zero files. Files already in processed/ or quarantine/ are left in place. Non-JSON files
 * such as {@code .gitkeep} are skipped.
 */
public final class IncomingSnapshotImporter {

    private final SnapshotImporter importer;
    private final Path incomingDir;

    public IncomingSnapshotImporter(
            Connection connection, Path incomingDir, Path processedDir, Path quarantineDir) {
        this.importer = new SnapshotImporter(connection, processedDir, quarantineDir);
        this.incomingDir = Objects.requireNonNull(incomingDir, "incomingDir");
    }

    public IncomingImportResult importAll() throws IOException, SQLException {
        if (!Files.isDirectory(incomingDir)) {
            return new IncomingImportResult(0, 0, 0);
        }

        List<Path> snapshots = listJsonSnapshots();
        int importedFiles = 0;
        int insertedRows = 0;
        int quarantinedFiles = 0;
        for (Path snapshot : snapshots) {
            if (!Files.isRegularFile(snapshot)) {
                continue;
            }
            ImportResult result = importer.importFile(snapshot);
            if (result.success()) {
                importedFiles++;
                insertedRows += result.insertedRows();
            } else {
                quarantinedFiles++;
            }
        }
        return new IncomingImportResult(importedFiles, insertedRows, quarantinedFiles);
    }

    private List<Path> listJsonSnapshots() throws IOException {
        List<Path> snapshots = new ArrayList<>();
        try (var stream = Files.list(incomingDir)) {
            stream.filter(Files::isRegularFile)
                    .filter(IncomingSnapshotImporter::isJsonSnapshot)
                    .forEach(snapshots::add);
        }
        snapshots.sort(Comparator.comparing(path -> path.getFileName().toString()));
        return snapshots;
    }

    static boolean isJsonSnapshot(Path path) {
        String name = path.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith(".json");
    }
}
