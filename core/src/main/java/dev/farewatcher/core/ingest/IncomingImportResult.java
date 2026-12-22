package dev.farewatcher.core.ingest;

/**
 * Totals from importing every JSON snapshot currently in the incoming folder.
 *
 * @param importedFiles valid snapshots moved to processed/
 * @param insertedRows new {@code fare_points} rows inserted
 * @param quarantinedFiles invalid snapshots moved to quarantine/
 */
public record IncomingImportResult(int importedFiles, int insertedRows, int quarantinedFiles) {}
