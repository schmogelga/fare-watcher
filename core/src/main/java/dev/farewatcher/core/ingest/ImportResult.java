package dev.farewatcher.core.ingest;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Outcome of importing one snapshot file.
 */
public final class ImportResult {

    public enum Status {
        IMPORTED,
        QUARANTINED
    }

    private final Status status;
    private final Path sourceFile;
    private final Path destinationFile;
    private final int insertedRows;
    private final List<String> errors;

    private ImportResult(
            Status status,
            Path sourceFile,
            Path destinationFile,
            int insertedRows,
            List<String> errors) {
        this.status = Objects.requireNonNull(status, "status");
        this.sourceFile = Objects.requireNonNull(sourceFile, "sourceFile");
        this.destinationFile = Objects.requireNonNull(destinationFile, "destinationFile");
        this.insertedRows = insertedRows;
        this.errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
    }

    public static ImportResult imported(Path sourceFile, Path processedFile, int insertedRows) {
        return new ImportResult(Status.IMPORTED, sourceFile, processedFile, insertedRows, List.of());
    }

    public static ImportResult quarantined(Path sourceFile, Path quarantineFile, List<String> errors) {
        return new ImportResult(Status.QUARANTINED, sourceFile, quarantineFile, 0, errors);
    }

    public Status status() {
        return status;
    }

    public Path sourceFile() {
        return sourceFile;
    }

    public Path destinationFile() {
        return destinationFile;
    }

    public int insertedRows() {
        return insertedRows;
    }

    public List<String> errors() {
        return errors;
    }

    public Optional<String> errorSummary() {
        if (errors.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(String.join("; ", errors));
    }

    public boolean success() {
        return status == Status.IMPORTED;
    }
}
