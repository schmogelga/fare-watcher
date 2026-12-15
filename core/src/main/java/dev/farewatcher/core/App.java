package dev.farewatcher.core;

import dev.farewatcher.core.db.Database;
import dev.farewatcher.core.ingest.ImportResult;
import dev.farewatcher.core.ingest.SnapshotImporter;

import java.nio.file.Path;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

/**
 * Core CLI entry point. Snapshot import (M2); aggregations live in
 * {@link dev.farewatcher.core.aggregate.FareAggregator} (M3). HTTP API arrives in M4.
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

        Path snapshotFile = null;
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
        snapshotFile = Path.of(positional.get(0));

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

                Defaults (from repo root):
                  --db data/fare-watcher.db
                  --processed data/snapshots/processed
                  --quarantine data/snapshots/quarantine
                """);
    }

    static String version() {
        return "0.0.1-SNAPSHOT";
    }
}
