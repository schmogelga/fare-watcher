package dev.farewatcher.core.http;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.farewatcher.core.db.CollectRunRepository;
import dev.farewatcher.core.ingest.ImportResult;
import dev.farewatcher.core.ingest.SnapshotImporter;
import dev.farewatcher.core.snapshot.Snapshot;
import dev.farewatcher.core.snapshot.SnapshotParser;
import dev.farewatcher.core.snapshot.SnapshotValidationException;

/**
 * Starts the scraper CLI as a separate process, then imports the snapshot on the serve
 * SQLite connection. Core waits up to {@value #SCRAPE_TIMEOUT_SECONDS} seconds so a live
 * calendar collect can finish.
 */
final class CollectService {

    private static final Pattern SNAPSHOT_LINE =
            Pattern.compile("^Wrote snapshot \\(\\d+ fares\\): (.+)$");
    static final long SCRAPE_TIMEOUT_SECONDS = 180;
    static final int LAST_SCRAPE_LOG_LINES = 12;
    private static final Duration SCRAPE_TIMEOUT = Duration.ofSeconds(SCRAPE_TIMEOUT_SECONDS);
    private static final Pattern UNSAFE_LOG =
            Pattern.compile("(?i)<\\s*html|cookie\\s*[:=]|password\\s*[:=]|authorization\\s*[:=]");
    private static final Pattern IATA = Pattern.compile("^[A-Z]{3}$");
    private static final Pattern ISO_DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private final Connection connection;
    private final CollectSettings settings;
    private final Object lock;

    CollectService(Connection connection, CollectSettings settings) {
        this(connection, settings, new Object());
    }

    CollectService(Connection connection, CollectSettings settings, Object lock) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.lock = Objects.requireNonNull(lock, "lock");
    }

    CollectOutcome collect(String origin, String destination, String fromDate, String toDate)
            throws IOException, SQLException, InterruptedException, CollectException {
        return collect(origin, destination, fromDate, toDate, CollectRunRepository.TRIGGER_MANUAL);
    }

    CollectOutcome collect(
            String origin, String destination, String fromDate, String toDate, String trigger)
            throws IOException, SQLException, InterruptedException, CollectException {
        synchronized (lock) {
            String startedAt = Instant.now().toString();
            clearScrapeLog();
            try {
                ensureRuntime();
                Files.createDirectories(settings.incomingDir());
                Files.createDirectories(settings.processedDir());
                Files.createDirectories(settings.quarantineDir());

                Path snapshot = runScraper(origin, destination, fromDate, toDate);
                SnapshotImporter importer =
                        new SnapshotImporter(
                                connection, settings.processedDir(), settings.quarantineDir());
                ImportResult result = importer.importFile(snapshot);
                String status =
                        result.success()
                                ? CollectRunRepository.STATUS_IMPORTED
                                : CollectRunRepository.STATUS_QUARANTINED;
                String error = result.success() ? null : result.errorSummary().orElse("snapshot validation failed");
                persistRun(
                        origin,
                        destination,
                        fromDate,
                        toDate,
                        trigger,
                        status,
                        startedAt,
                        collectedAtFrom(result.destinationFile()),
                        error);
                return CollectOutcome.from(origin, destination, fromDate, toDate, result);
            } catch (CollectException e) {
                persistRun(
                        origin,
                        destination,
                        fromDate,
                        toDate,
                        trigger,
                        CollectRunRepository.STATUS_FAILED,
                        startedAt,
                        null,
                        e.getMessage());
                throw e;
            } catch (InterruptedException e) {
                persistRun(
                        origin,
                        destination,
                        fromDate,
                        toDate,
                        trigger,
                        CollectRunRepository.STATUS_FAILED,
                        startedAt,
                        null,
                        "collect interrupted");
                throw e;
            } catch (IOException | SQLException | RuntimeException e) {
                persistRun(
                        origin,
                        destination,
                        fromDate,
                        toDate,
                        trigger,
                        CollectRunRepository.STATUS_FAILED,
                        startedAt,
                        null,
                        e.getMessage());
                throw e;
            }
        }
    }

    static String normalizeIata(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return IATA.matcher(normalized).matches() ? normalized : null;
    }

    static String normalizeDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return ISO_DATE.matcher(trimmed).matches() ? trimmed : null;
    }

    private void ensureRuntime() throws CollectException {
        Path node = settings.nodeExecutable();
        if (node.isAbsolute() || node.getNameCount() > 1) {
            if (!Files.isRegularFile(node) || !Files.isExecutable(node)) {
                throw new CollectException(
                        503, "Node executable not found: " + node.toAbsolutePath());
            }
        }
        Path scraper = settings.scraperScript();
        if (!Files.isRegularFile(scraper)) {
            throw new CollectException(
                    503, "Scraper path not found: " + scraper.toAbsolutePath());
        }
    }

    private Path runScraper(String origin, String destination, String fromDate, String toDate)
            throws IOException, InterruptedException, CollectException {
        List<String> command = new ArrayList<>();
        command.add(settings.nodeExecutable().toString());
        command.add(settings.scraperScript().toAbsolutePath().toString());
        command.add("--origin");
        command.add(origin);
        command.add("--destination");
        command.add(destination);
        command.add("--from-date");
        command.add(fromDate);
        command.add("--to-date");
        command.add(toDate);
        command.add("--out-dir");
        command.add(settings.incomingDir().toAbsolutePath().toString());
        command.add("--log-file");
        command.add(settings.logFile().toAbsolutePath().toString());

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(false);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new CollectException(
                    503,
                    "Unable to start scraper process ("
                            + settings.nodeExecutable()
                            + " "
                            + settings.scraperScript()
                            + "): "
                            + e.getMessage());
        }

        ExecutorService readers = Executors.newFixedThreadPool(2);
        Future<String> stdoutFuture = readers.submit(() -> readFully(process.getInputStream()));
        Future<String> stderrFuture = readers.submit(() -> readFully(process.getErrorStream()));
        boolean finished;
        String stdout;
        String stderr;
        try {
            finished = process.waitFor(SCRAPE_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                throw new CollectException(
                        504,
                        withLastScrapeLog(
                                "Scraper process timed out after "
                                        + SCRAPE_TIMEOUT_SECONDS
                                        + " seconds"));
            }
            stdout = stdoutFuture.get();
            stderr = stderrFuture.get();
        } catch (ExecutionException e) {
            process.destroyForcibly();
            throw new IOException("Unable to read scraper process output", e.getCause());
        } finally {
            readers.shutdownNow();
        }
        if (process.exitValue() != 0) {
            throw new CollectException(
                    502,
                    withLastScrapeLog(
                            "Scraper process failed (exit "
                                    + process.exitValue()
                                    + "): "
                                    + scrapeFailureDetail(stdout, stderr)));
        }

        Path snapshot = snapshotPathFromStdout(stdout);
        if (snapshot == null || !Files.isRegularFile(snapshot)) {
            throw new CollectException(
                    502,
                    withLastScrapeLog(
                            "Scraper did not write a snapshot file. Output: " + stdout.trim()));
        }
        return snapshot;
    }

    private String withLastScrapeLog(String message) {
        String logs = lastScrapeLogLines();
        if (logs.isBlank()) {
            return message;
        }
        return message + "\nLast scraper log:\n" + logs;
    }

    private String lastScrapeLogLines() {
        List<String> kept = safeScrapeLogLines();
        int from = Math.max(0, kept.size() - LAST_SCRAPE_LOG_LINES);
        return String.join("\n", kept.subList(from, kept.size()));
    }

    /** Full safe scraper log for this Collect run. Empty when the CLI wrote none. */
    String savedScrapeLog() {
        return String.join("\n", safeScrapeLogLines());
    }

    private List<String> safeScrapeLogLines() {
        Path logFile = settings.logFile();
        if (!Files.isRegularFile(logFile)) {
            return List.of();
        }
        try {
            List<String> lines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            List<String> kept = new ArrayList<>();
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || UNSAFE_LOG.matcher(trimmed).find()) {
                    continue;
                }
                kept.add(trimmed);
            }
            return kept;
        } catch (IOException e) {
            return List.of();
        }
    }

    private void clearScrapeLog() {
        Path logFile = settings.logFile();
        try {
            Path parent = logFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.deleteIfExists(logFile);
        } catch (IOException ignored) {
            // A leftover log is filtered when this run writes none; saved history stays in SQLite.
        }
    }

    private void persistRun(
            String origin,
            String destination,
            String fromDate,
            String toDate,
            String trigger,
            String status,
            String startedAt,
            String collectedAt,
            String error)
            throws SQLException {
        new CollectRunRepository(connection)
                .save(
                        origin,
                        destination,
                        fromDate,
                        toDate,
                        trigger,
                        status,
                        startedAt,
                        Instant.now().toString(),
                        collectedAt,
                        error,
                        savedScrapeLog());
    }

    private static String collectedAtFrom(Path snapshotFile) {
        if (snapshotFile == null || !Files.isRegularFile(snapshotFile)) {
            return null;
        }
        try {
            Snapshot snapshot = SnapshotParser.parse(snapshotFile);
            return snapshot.collectedAt().toString();
        } catch (SnapshotValidationException e) {
            return null;
        }
    }

    static String scrapeFailureDetail(String stdout, String stderr) {
        String detail = stderr == null || stderr.isBlank() ? stdout : stderr;
        if (detail == null) {
            return "";
        }
        for (String line : detail.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("Scrape failed:")) {
                return trimmed;
            }
        }
        return detail.trim();
    }

    private static String readFully(InputStream stream) throws IOException {
        return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }

    private Path snapshotPathFromStdout(String stdout) {
        for (String line : stdout.split("\\R")) {
            Matcher matcher = SNAPSHOT_LINE.matcher(line.trim());
            if (matcher.matches()) {
                return Path.of(matcher.group(1).trim());
            }
        }
        return null;
    }

    record CollectOutcome(
            String origin,
            String destination,
            String fromDate,
            String toDate,
            ImportResult importResult) {
        static CollectOutcome from(
                String origin,
                String destination,
                String fromDate,
                String toDate,
                ImportResult importResult) {
            return new CollectOutcome(origin, destination, fromDate, toDate, importResult);
        }
    }

    static final class CollectException extends Exception {
        private final int status;

        CollectException(int status, String message) {
            super(message);
            this.status = status;
        }

        int status() {
            return status;
        }
    }
}
