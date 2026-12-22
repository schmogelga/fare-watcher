package dev.farewatcher.core.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Persists Collect times for each tracked route in SQLite. A new tracking starts with
 * 10:00 and 16:00 America/Sao_Paulo. Add, remove, and edit apply to one tracking. At
 * least one time stays. A duplicate time on the same tracking is rejected.
 */
public final class CollectTimeRepository {

    public enum AddResult {
        ADDED,
        DUPLICATE,
        UNKNOWN_ROUTE
    }

    public enum RemoveResult {
        REMOVED,
        NOT_FOUND,
        LAST_TIME,
        UNKNOWN_ROUTE
    }

    public enum EditResult {
        EDITED,
        NOT_FOUND,
        DUPLICATE,
        UNKNOWN_ROUTE
    }

    private static final String LIST = """
            SELECT time FROM tracked_route_times
            WHERE tracked_route_id = ?
            ORDER BY time
            """;

    private static final String INSERT =
            "INSERT INTO tracked_route_times (tracked_route_id, time) VALUES (?, ?)";

    private static final String DELETE_ONE =
            "DELETE FROM tracked_route_times WHERE tracked_route_id = ? AND time = ?";

    private static final String DELETE_ROUTE =
            "DELETE FROM tracked_route_times WHERE tracked_route_id = ?";

    private static final String DISTINCT_TIMES = """
            SELECT DISTINCT time FROM tracked_route_times
            ORDER BY time
            """;

    private static final String ROUTES_WITH_TIME = """
            SELECT tracked_route_id FROM tracked_route_times
            WHERE time = ?
            """;

    private final Connection connection;

    public CollectTimeRepository(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public List<String> list(long trackedRouteId) throws SQLException {
        List<String> times = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(LIST)) {
            statement.setLong(1, trackedRouteId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    times.add(rs.getString("time"));
                }
            }
        }
        return List.copyOf(times);
    }

    public void insertDefaults(long trackedRouteId) throws SQLException {
        insertAll(trackedRouteId, CollectTimes.DEFAULTS);
    }

    public void insertAll(long trackedRouteId, List<String> times) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
            for (String time : times) {
                statement.setLong(1, trackedRouteId);
                statement.setString(2, requireNormalized(time));
                statement.executeUpdate();
            }
        }
    }

    public AddResult add(long trackedRouteId, String time) throws SQLException {
        if (!routeExists(trackedRouteId)) {
            return AddResult.UNKNOWN_ROUTE;
        }
        String normalized = requireNormalized(time);
        if (list(trackedRouteId).contains(normalized)) {
            return AddResult.DUPLICATE;
        }
        try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
            statement.setLong(1, trackedRouteId);
            statement.setString(2, normalized);
            statement.executeUpdate();
        }
        return AddResult.ADDED;
    }

    public RemoveResult remove(long trackedRouteId, String time) throws SQLException {
        if (!routeExists(trackedRouteId)) {
            return RemoveResult.UNKNOWN_ROUTE;
        }
        String normalized = requireNormalized(time);
        List<String> times = list(trackedRouteId);
        if (!times.contains(normalized)) {
            return RemoveResult.NOT_FOUND;
        }
        if (times.size() <= 1) {
            return RemoveResult.LAST_TIME;
        }
        try (PreparedStatement statement = connection.prepareStatement(DELETE_ONE)) {
            statement.setLong(1, trackedRouteId);
            statement.setString(2, normalized);
            statement.executeUpdate();
        }
        return RemoveResult.REMOVED;
    }

    public EditResult edit(long trackedRouteId, String from, String to) throws SQLException {
        if (!routeExists(trackedRouteId)) {
            return EditResult.UNKNOWN_ROUTE;
        }
        String fromTime = requireNormalized(from);
        String toTime = requireNormalized(to);
        List<String> times = list(trackedRouteId);
        if (!times.contains(fromTime)) {
            return EditResult.NOT_FOUND;
        }
        if (fromTime.equals(toTime)) {
            return EditResult.EDITED;
        }
        if (times.contains(toTime)) {
            return EditResult.DUPLICATE;
        }
        try (PreparedStatement statement =
                connection.prepareStatement(
                        """
                        UPDATE tracked_route_times
                        SET time = ?
                        WHERE tracked_route_id = ? AND time = ?
                        """)) {
            statement.setString(1, toTime);
            statement.setLong(2, trackedRouteId);
            statement.setString(3, fromTime);
            statement.executeUpdate();
        }
        return EditResult.EDITED;
    }

    public void deleteForRoute(long trackedRouteId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(DELETE_ROUTE)) {
            statement.setLong(1, trackedRouteId);
            statement.executeUpdate();
        }
    }

    public List<String> listDistinctTimes() throws SQLException {
        List<String> times = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(DISTINCT_TIMES);
                ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                times.add(rs.getString("time"));
            }
        }
        return List.copyOf(times);
    }

    public Set<Long> routeIdsWithTime(String time) throws SQLException {
        String normalized = requireNormalized(time);
        Set<Long> ids = new LinkedHashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(ROUTES_WITH_TIME)) {
            statement.setString(1, normalized);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong("tracked_route_id"));
                }
            }
        }
        return Set.copyOf(ids);
    }

    public boolean hasTimes(long trackedRouteId) throws SQLException {
        return !list(trackedRouteId).isEmpty();
    }

    private boolean routeExists(long trackedRouteId) throws SQLException {
        try (PreparedStatement statement =
                connection.prepareStatement("SELECT 1 FROM tracked_routes WHERE id = ?")) {
            statement.setLong(1, trackedRouteId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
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
