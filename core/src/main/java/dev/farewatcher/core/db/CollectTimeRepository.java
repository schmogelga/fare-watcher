package dev.farewatcher.core.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Persists the shared Collect times in SQLite. An empty table means none have been saved
 * yet, so listing returns the default 10:00 and 16:00 America/Sao_Paulo times. The first
 * add or remove writes those defaults, then applies the change. At least one time stays.
 */
public final class CollectTimeRepository {

    public enum AddResult {
        ADDED,
        DUPLICATE
    }

    public enum RemoveResult {
        REMOVED,
        NOT_FOUND,
        LAST_TIME
    }

    private static final String LIST = """
            SELECT time FROM collect_times
            ORDER BY time
            """;

    private static final String COUNT = "SELECT COUNT(*) FROM collect_times";

    private static final String INSERT = "INSERT INTO collect_times (time) VALUES (?)";

    private static final String DELETE = "DELETE FROM collect_times WHERE time = ?";

    private final Connection connection;

    public CollectTimeRepository(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    /** Saved times, or the defaults when none have been saved yet. */
    public List<String> listEffective() throws SQLException {
        List<String> saved = listSaved();
        if (saved.isEmpty()) {
            return CollectTimes.DEFAULTS;
        }
        return saved;
    }

    public AddResult add(String time) throws SQLException {
        String normalized = requireNormalized(time);
        if (listEffective().contains(normalized)) {
            return AddResult.DUPLICATE;
        }
        materializeDefaultsIfEmpty();
        try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
            statement.setString(1, normalized);
            statement.executeUpdate();
        }
        return AddResult.ADDED;
    }

    public RemoveResult remove(String time) throws SQLException {
        String normalized = requireNormalized(time);
        List<String> effective = listEffective();
        if (!effective.contains(normalized)) {
            return RemoveResult.NOT_FOUND;
        }
        if (effective.size() <= 1) {
            return RemoveResult.LAST_TIME;
        }
        materializeDefaultsIfEmpty();
        try (PreparedStatement statement = connection.prepareStatement(DELETE)) {
            statement.setString(1, normalized);
            statement.executeUpdate();
        }
        return RemoveResult.REMOVED;
    }

    public int savedCount() throws SQLException {
        return count();
    }

    private void materializeDefaultsIfEmpty() throws SQLException {
        if (count() > 0) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
            for (String time : CollectTimes.DEFAULTS) {
                statement.setString(1, time);
                statement.executeUpdate();
            }
        }
    }

    private List<String> listSaved() throws SQLException {
        List<String> times = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(LIST);
                ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                times.add(rs.getString("time"));
            }
        }
        return List.copyOf(times);
    }

    private boolean contains(String time) throws SQLException {
        try (PreparedStatement statement =
                connection.prepareStatement("SELECT 1 FROM collect_times WHERE time = ?")) {
            statement.setString(1, time);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        }
    }

    private int count() throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(COUNT);
                ResultSet rs = statement.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static String requireNormalized(String time) {
        String normalized = CollectTimes.normalize(time);
        if (normalized == null) {
            throw new IllegalArgumentException("time must be HH:mm");
        }
        return normalized;
    }
}
