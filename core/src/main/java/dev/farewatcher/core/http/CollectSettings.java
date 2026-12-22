package dev.farewatcher.core.http;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Paths used by {@code POST /v1/collect}: Node, scraper CLI, snapshot directories, and the
 * live scraper step log.
 */
public final class CollectSettings {

    private final Path nodeExecutable;
    private final Path scraperScript;
    private final Path incomingDir;
    private final Path processedDir;
    private final Path quarantineDir;
    private final Path logFile;

    public CollectSettings(
            Path nodeExecutable,
            Path scraperScript,
            Path incomingDir,
            Path processedDir,
            Path quarantineDir) {
        this(
                nodeExecutable,
                scraperScript,
                incomingDir,
                processedDir,
                quarantineDir,
                defaultLogFile());
    }

    public CollectSettings(
            Path nodeExecutable,
            Path scraperScript,
            Path incomingDir,
            Path processedDir,
            Path quarantineDir,
            Path logFile) {
        this.nodeExecutable = Objects.requireNonNull(nodeExecutable, "nodeExecutable");
        this.scraperScript = Objects.requireNonNull(scraperScript, "scraperScript");
        this.incomingDir = Objects.requireNonNull(incomingDir, "incomingDir");
        this.processedDir = Objects.requireNonNull(processedDir, "processedDir");
        this.quarantineDir = Objects.requireNonNull(quarantineDir, "quarantineDir");
        this.logFile = Objects.requireNonNull(logFile, "logFile");
    }

    /** Repo-relative defaults whether Core is started from {@code core/} or the repo root. */
    public static CollectSettings defaults() {
        return new CollectSettings(
                Path.of("node"),
                firstExisting(Path.of("../scraper/bin/cli.js"), Path.of("scraper/bin/cli.js")),
                firstExisting(
                        Path.of("../data/snapshots/incoming"), Path.of("data/snapshots/incoming")),
                firstExisting(
                        Path.of("../data/snapshots/processed"), Path.of("data/snapshots/processed")),
                firstExisting(
                        Path.of("../data/snapshots/quarantine"),
                        Path.of("data/snapshots/quarantine")),
                defaultLogFile());
    }

    static Path defaultLogFile() {
        return firstExisting(Path.of("../data/logs/scraper.log"), Path.of("data/logs/scraper.log"));
    }

    public Path nodeExecutable() {
        return nodeExecutable;
    }

    public Path scraperScript() {
        return scraperScript;
    }

    public Path incomingDir() {
        return incomingDir;
    }

    public Path processedDir() {
        return processedDir;
    }

    public Path quarantineDir() {
        return quarantineDir;
    }

    public Path logFile() {
        return logFile;
    }

    private static Path firstExisting(Path preferred, Path fallback) {
        if (Files.exists(preferred) || Files.exists(preferred.getParent() == null ? preferred : preferred.getParent())) {
            return preferred;
        }
        if (Files.exists(fallback) || Files.exists(fallback.getParent() == null ? fallback : fallback.getParent())) {
            return fallback;
        }
        return preferred;
    }
}
