package dev.farewatcher.core.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Persists Collect runs and the scraper log text copied from that run (T3).
 *
 * <p>A later Collect that replaces {@code data/logs/scraper.log} does not erase an earlier
 * saved log. Every run is kept; this store has no retention cap.
 */
public final class CollectRunRepository {

    public static final String TRIGGER_MANUAL = "manual";
    public static final String TRIGGER_SCHEDULED = "scheduled";
    public static final String STATUS_IMPORTED = "imported";
    public static final String STATUS_QUARANTINED = "quarantined";
    public static final String STATUS_FAILED = "failed";

    private static final String INSERT = """
            INSERT INTO collect_runs (
              origin, destination, from_date, to_date, trigger, status,
              started_at, finished_at, collected_at, error, scraper_log
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String LIST_ROUTE = """
            SELECT id, origin, destination, from_date, to_date, trigger, status,
                   started_at, finished_at, collected_at, error, scraper_log
            FROM collect_runs
            WHERE origin = ? AND destination = ? AND from_date = ? AND to_date = ?
            ORDER BY id DESC
            """;

    private static final String LIST_ALL = """
            SELECT id, origin, destination, from_date, to_date, trigger, status,
                   started_at, finished_at, collected_at, error, scraper_log
            FROM collect_runs
            ORDER BY id
            """;

    private static final String LIST_ALL_NEWEST = """
            SELECT id, origin, destination, from_date, to_date, trigger, status,
                   started_at, finished_at, collected_at, error, scraper_log
            FROM collect_runs
            ORDER BY id DESC
            """;

    private final Connection connection;

    public CollectRunRepository(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public CollectRun save(
            String origin,
            String destination,
            String fromDate,
            String toDate,
            String trigger,
            String status,
            String startedAt,
            String finishedAt,
            String collectedAt,
            String error,
            String scraperLog)
            throws SQLException {
        String log = scraperLog == null ? "" : scraperLog;
        try (PreparedStatement statement =
                connection.prepareStatement(INSERT, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, origin);
            statement.setString(2, destination);
            statement.setString(3, fromDate);
            statement.setString(4, toDate);
            statement.setString(5, trigger);
            statement.setString(6, status);
            statement.setString(7, startedAt);
            statement.setString(8, finishedAt);
            if (collectedAt == null) {
                statement.setNull(9, Types.VARCHAR);
            } else {
                statement.setString(9, collectedAt);
            }
            if (error == null) {
                statement.setNull(10, Types.VARCHAR);
            } else {
                statement.setString(10, error);
            }
            statement.setString(11, log);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("collect run insert did not return an id");
                }
                return new CollectRun(
                        keys.getLong(1),
                        origin,
                        destination,
                        fromDate,
                        toDate,
                        trigger,
                        status,
                        startedAt,
                        finishedAt,
                        collectedAt,
                        error,
                        log);
            }
        }
    }

    /** Collect runs for one registered window, newest first. */
    public List<CollectRun> listForRoute(
            String origin, String destination, String fromDate, String toDate) throws SQLException {
        List<CollectRun> runs = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(LIST_ROUTE)) {
            statement.setString(1, origin);
            statement.setString(2, destination);
            statement.setString(3, fromDate);
            statement.setString(4, toDate);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    runs.add(read(rs));
                }
            }
        }
        return List.copyOf(runs);
    }

    public List<CollectRun> listAll() throws SQLException {
        return list(LIST_ALL);
    }

    /** Every Collect run, newest first. Tracking registration is not required. */
    public List<CollectRun> listAllNewestFirst() throws SQLException {
        return list(LIST_ALL_NEWEST);
    }

    private List<CollectRun> list(String sql) throws SQLException {
        List<CollectRun> runs = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                runs.add(read(rs));
            }
        }
        return List.copyOf(runs);
    }

    public int count() throws SQLException {
        try (PreparedStatement statement =
                        connection.prepareStatement("SELECT COUNT(*) FROM collect_runs");
                ResultSet rs = statement.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static CollectRun read(ResultSet rs) throws SQLException {
        return new CollectRun(
                rs.getLong("id"),
                rs.getString("origin"),
                rs.getString("destination"),
                rs.getString("from_date"),
                rs.getString("to_date"),
                rs.getString("trigger"),
                rs.getString("status"),
                rs.getString("started_at"),
                rs.getString("finished_at"),
                rs.getString("collected_at"),
                rs.getString("error"),
                rs.getString("scraper_log"));
    }
}
