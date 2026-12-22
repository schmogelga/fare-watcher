package dev.farewatcher.core;

import dev.farewatcher.core.db.Database;
import dev.farewatcher.core.http.ApiConfig;
import dev.farewatcher.core.http.ApiServer;
import dev.farewatcher.core.http.CollectSettings;
import dev.farewatcher.core.ingest.ImportResult;
import dev.farewatcher.core.ingest.SnapshotImporter;

import java.nio.file.Path;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

/**
 * Core CLI entry point. Snapshot import (M2); aggregations in
 * {@link dev.farewatcher.core.aggregate.FareAggregator} (M3); localhost HTTP API (M4).
 */
public final class App {

    private App() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("fare-watcher-core " + version());
            return;
        }

        String command = args[0];
        if ("import".equals(command)) {
            int exit = runImport(List.of(args).subList(1, args.length));
            if (exit != 0) {
                System.exit(exit);
            }
            return;
        }
        if ("serve".equals(command)) {
            int exit = runServe(List.of(args).subList(1, args.length));
            if (exit != 0) {
                System.exit(exit);
            }
            return;
        }

        System.err.println("Unknown command: " + command);
        printUsage();
        System.exit(2);
    }

    static int runImport(List<String> args) throws Exception {
        if (args.isEmpty()) {
            System.err.println("import requires a snapshot file path");
            printUsage();
            return 2;
        }

        Path dbPath = Path.of("data/fare-watcher.db");
        Path processedDir = Path.of("data/snapshots/processed");
        Path quarantineDir = Path.of("data/snapshots/quarantine");

        List<String> positional = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--db" -> {
                    dbPath = Path.of(requireValue(args, ++i, "--db"));
                }
                case "--processed" -> {
                    processedDir = Path.of(requireValue(args, ++i, "--processed"));
                }
                case "--quarantine" -> {
                    quarantineDir = Path.of(requireValue(args, ++i, "--quarantine"));
                }
                case "--help", "-h" -> {
                    printUsage();
                    return 0;
                }
                default -> {
                    if (arg.startsWith("-")) {
                        System.err.println("Unknown option: " + arg);
                        printUsage();
                        return 2;
                    }
                    positional.add(arg);
                }
            }
        }

        if (positional.size() != 1) {
            System.err.println("import expects exactly one snapshot file path");
            printUsage();
            return 2;
        }
        Path snapshotFile = Path.of(positional.get(0));

        try (Connection connection = Database.open(dbPath)) {
            SnapshotImporter importer = new SnapshotImporter(connection, processedDir, quarantineDir);
            ImportResult result = importer.importFile(snapshotFile);
            if (result.success()) {
                System.out.printf(
                        "Imported %s → %s (%d new row(s))%n",
                        result.sourceFile(),
                        result.destinationFile(),
                        result.insertedRows());
                return 0;
            }
            System.err.printf(
                    "Quarantined %s → %s%n%s%n",
                    result.sourceFile(),
                    result.destinationFile(),
                    result.errorSummary().orElse("validation failed"));
            return 1;
        }
    }

    static int runServe(List<String> args) throws Exception {
        String host = ApiConfig.DEFAULT_HOST;
        int port = ApiConfig.DEFAULT_PORT;
        Path dbPath = Path.of("data/fare-watcher.db");
        Path openApiPath = defaultOpenApiPath();
        CollectSettings defaults = CollectSettings.defaults();
        Path nodeExecutable = defaults.nodeExecutable();
        Path scraperScript = defaults.scraperScript();
        Path incomingDir = defaults.incomingDir();
        Path processedDir = defaults.processedDir();
        Path quarantineDir = defaults.quarantineDir();

        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--host" -> host = requireValue(args, ++i, "--host");
                case "--port" -> port = Integer.parseInt(requireValue(args, ++i, "--port"));
                case "--db" -> dbPath = Path.of(requireValue(args, ++i, "--db"));
                case "--openapi" -> openApiPath = Path.of(requireValue(args, ++i, "--openapi"));
                case "--node" -> nodeExecutable = Path.of(requireValue(args, ++i, "--node"));
                case "--scraper" -> scraperScript = Path.of(requireValue(args, ++i, "--scraper"));
                case "--incoming" -> incomingDir = Path.of(requireValue(args, ++i, "--incoming"));
                case "--processed" -> processedDir = Path.of(requireValue(args, ++i, "--processed"));
                case "--quarantine" -> quarantineDir = Path.of(requireValue(args, ++i, "--quarantine"));
                case "--help", "-h" -> {
                    printUsage();
                    return 0;
                }
                default -> {
                    System.err.println("Unknown option: " + arg);
                    printUsage();
                    return 2;
                }
            }
        }

        CollectSettings collectSettings =
                new CollectSettings(
                        nodeExecutable,
                        scraperScript,
                        incomingDir,
                        processedDir,
                        quarantineDir,
                        CollectSettings.defaults().logFile());
        ApiConfig config = new ApiConfig(host, port, dbPath, collectSettings);
        try (ApiServer server = ApiServer.startServing(config, openApiPath)) {
            System.out.printf(
                    "fare-watcher-core API listening on http://%s:%d (db=%s)%n",
                    server.boundAddress().getHostString(),
                    server.boundPort(),
                    dbPath.toAbsolutePath());
            // Block until JVM exit (Ctrl+C).
            Thread.currentThread().join();
        }
        return 0;
    }

    /**
     * Resolves the checked-in OpenAPI file whether the process is started from {@code core/}
     * or the repo root.
     */
    static Path defaultOpenApiPath() {
        Path fromCore = Path.of("../docs/openapi-v0.yaml");
        if (java.nio.file.Files.isRegularFile(fromCore)) {
            return fromCore;
        }
        Path fromRoot = Path.of("docs/openapi-v0.yaml");
        if (java.nio.file.Files.isRegularFile(fromRoot)) {
            return fromRoot;
        }
        return fromCore;
    }

    private static String requireValue(List<String> args, int index, String option) {
        if (index >= args.size()) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args.get(index);
    }

    private static void printUsage() {
        System.err.println(
                """
                Usage:
                  fare-watcher-core
                  fare-watcher-core import <snapshot.json> [--db path] [--processed dir] [--quarantine dir]
                  fare-watcher-core serve [--host 127.0.0.1] [--port 8080] [--db path] [--openapi path]
                    [--node path] [--scraper path] [--incoming dir] [--processed dir] [--quarantine dir]

                Defaults (from repo root):
                  --db data/fare-watcher.db
                  --processed data/snapshots/processed
                  --quarantine data/snapshots/quarantine
                  --incoming data/snapshots/incoming
                  --node node
                  --scraper scraper/bin/cli.js
                  --host 127.0.0.1
                  --port 8080
                  --openapi docs/openapi-v0.yaml (or ../docs/openapi-v0.yaml from core/)
                """);
    }

    static String version() {
        return "0.0.1-SNAPSHOT";
    }
}
