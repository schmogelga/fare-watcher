package dev.farewatcher.core.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Persists tracked routes in SQLite (T1). Registrations survive reopen. Listing keeps
 * insertion order so later scheduled Collect can run routes as they were registered.
 *
 * <p>The same origin-destination pair may be saved more than once when the windows differ,
 * or even when they match: each save is a separate row. The stored window is the calendar
 * dates given at insert; this store does not roll those dates forward.
 *
 * <p>Deleting a registration removes only that row and its Collect times. Collect runs
 * and fare points stay. A new tracking starts with 10:00 and 16:00 America/Sao_Paulo.
 */
public final class TrackedRouteRepository {

    private static final String INSERT = """
            INSERT INTO tracked_routes (origin, destination, from_date, to_date, created_at)
            VALUES (?, ?, ?, ?, ?)
            """;

    private static final String LIST = """
            SELECT id, origin, destination, from_date, to_date, created_at
            FROM tracked_routes
            ORDER BY id
            """;

    private static final String FIND = """
            SELECT id, origin, destination, from_date, to_date, created_at
            FROM tracked_routes
            WHERE id = ?
            """;

    private static final String DELETE = """
            DELETE FROM tracked_routes
            WHERE id = ?
            """;

    private final Connection connection;
    private final CollectTimeRepository times;

    public TrackedRouteRepository(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.times = new CollectTimeRepository(connection);
    }

    /**
     * Saves one tracked route and returns the stored row, including the assigned id.
     */
    public TrackedRoute save(String origin, String destination, String fromDate, String toDate)
            throws SQLException {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(fromDate, "fromDate");
        Objects.requireNonNull(toDate, "toDate");
        String createdAt = Instant.now().toString();
        try (PreparedStatement statement =
                connection.prepareStatement(INSERT, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, origin);
            statement.setString(2, destination);
            statement.setString(3, fromDate);
            statement.setString(4, toDate);
            statement.setString(5, createdAt);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("tracked route insert did not return an id");
                }
                long id = keys.getLong(1);
                times.insertDefaults(id);
                return new TrackedRoute(id, origin, destination, fromDate, toDate, createdAt);
            }
        }
    }

    /** All tracked routes in registration order (ascending id). */
    public List<TrackedRoute> list() throws SQLException {
        List<TrackedRoute> routes = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(LIST);
                ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                routes.add(read(rs));
            }
        }
        return List.copyOf(routes);
    }

    public Optional<TrackedRoute> find(long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(FIND)) {
            statement.setLong(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(read(rs));
            }
        }
    }

    /**
     * Removes one tracked-route registration and its Collect times. Collect runs, fare
     * points, and airports stay. Returns {@code true} when a row was deleted.
     */
    public boolean delete(long id) throws SQLException {
        times.deleteForRoute(id);
        try (PreparedStatement statement = connection.prepareStatement(DELETE)) {
            statement.setLong(1, id);
            return statement.executeUpdate() > 0;
        }
    }

    public int count() throws SQLException {
        try (PreparedStatement statement =
                        connection.prepareStatement("SELECT COUNT(*) FROM tracked_routes");
                ResultSet rs = statement.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static TrackedRoute read(ResultSet rs) throws SQLException {
        return new TrackedRoute(
                rs.getLong("id"),
                rs.getString("origin"),
                rs.getString("destination"),
                rs.getString("from_date"),
                rs.getString("to_date"),
                rs.getString("created_at"));
    }
}
