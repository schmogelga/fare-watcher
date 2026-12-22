package dev.farewatcher.core.db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Opens SQLite and applies the fare-points schema, the airport catalog seed, tracked routes,
 * Collect-run history, and per-tracking Collect times.
 */
public final class Database {

    private Database() {}

    public static Connection open(Path dbPath) throws SQLException {
        Path absolute = dbPath.toAbsolutePath();
        Path parent = absolute.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (Exception e) {
                throw new SQLException("Unable to create database directory: " + parent, e);
            }
        }
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + absolute);
        migrate(connection);
        return connection;
    }

    public static void migrate(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(Schema.FARE_POINTS);
            statement.execute(Schema.FARE_POINTS_ROUTE_INDEX);
            statement.execute(Schema.AIRPORTS);
            statement.execute(Schema.TRACKED_ROUTES);
            statement.execute(Schema.COLLECT_RUNS);
            statement.execute(Schema.COLLECT_RUNS_ROUTE_INDEX);
            statement.execute(Schema.TRACKED_ROUTE_TIMES);
        }
        migrateCollectTimesOntoTrackings(connection);
        AirportCatalog.seed(connection);
    }

    /**
     * Copies the former shared Collect-times list onto each existing tracking, then drops
     * that shared table. An empty or missing shared list becomes the defaults 10:00 and
     * 16:00. A tracking that already has times is left unchanged.
     */
    static void migrateCollectTimesOntoTrackings(Connection connection) throws SQLException {
        List<String> inherited = CollectTimes.DEFAULTS;
        boolean hadSharedTable = tableExists(connection, "collect_times");
        if (hadSharedTable) {
            List<String> saved = listLegacyTimes(connection);
            if (!saved.isEmpty()) {
                inherited = saved;
            }
        }
        CollectTimeRepository times = new CollectTimeRepository(connection);
        TrackedRouteRepository routes = new TrackedRouteRepository(connection);
        for (TrackedRoute route : routes.list()) {
            if (!times.hasTimes(route.id())) {
                times.insertAll(route.id(), inherited);
            }
        }
        if (hadSharedTable) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE IF EXISTS collect_times");
            }
        }
    }

    private static List<String> listLegacyTimes(Connection connection) throws SQLException {
        List<String> times = new ArrayList<>();
        try (PreparedStatement statement =
                        connection.prepareStatement("SELECT time FROM collect_times ORDER BY time");
                ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                times.add(rs.getString("time"));
            }
        }
        return times;
    }

    private static boolean tableExists(Connection connection, String name) throws SQLException {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?")) {
            statement.setString(1, name);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        }
    }
}
