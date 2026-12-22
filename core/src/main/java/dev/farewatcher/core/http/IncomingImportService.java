package dev.farewatcher.core.http;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

import dev.farewatcher.core.ingest.IncomingImportResult;
import dev.farewatcher.core.ingest.IncomingSnapshotImporter;

/**
 * Imports every incoming JSON snapshot on the serve SQLite connection.
 *
 * <p>Shares {@code ingestLock} with {@link CollectService} so collect and incoming import
 * do not move the same files at once.
 */
final class IncomingImportService {

    private final IncomingSnapshotImporter importer;
    private final Object ingestLock;

    IncomingImportService(Connection connection, CollectSettings settings, Object ingestLock) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(settings, "settings");
        this.ingestLock = Objects.requireNonNull(ingestLock, "ingestLock");
        this.importer =
                new IncomingSnapshotImporter(
                        connection,
                        settings.incomingDir(),
                        settings.processedDir(),
                        settings.quarantineDir());
    }

    IncomingImportResult importIncoming() throws IOException, SQLException {
        synchronized (ingestLock) {
            return importer.importAll();
        }
    }
}
