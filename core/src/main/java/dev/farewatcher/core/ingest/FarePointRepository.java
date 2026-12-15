package dev.farewatcher.core.ingest;

import dev.farewatcher.core.snapshot.FareRow;
import dev.farewatcher.core.snapshot.Snapshot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;

/**
 * Inserts raw fare points with idempotent conflict handling.
 */
public final class FarePointRepository {

    private static final String INSERT = """
            INSERT OR IGNORE INTO fare_points (
              schema_version, collected_at, origin, destination, trip_type, source,
              departure_date, price, currency, imported_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String COUNT = "SELECT COUNT(*) FROM fare_points";

    private final Connection connection;

    public FarePointRepository(Connection connection) {
        this.connection = connection;
    }

    /**
     * Inserts fare rows from a snapshot. Existing idempotent keys are skipped.
     *
     * @return number of newly inserted rows
     */
    public int insertSnapshot(Snapshot snapshot) throws SQLException {
        String importedAt = Instant.now().toString();
        int inserted = 0;
        try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
            for (FareRow fare : snapshot.fares()) {
                String currency = fare.currency().orElse(snapshot.currency());
                statement.setString(1, snapshot.schemaVersion());
                statement.setString(2, snapshot.collectedAt().toString());
                statement.setString(3, snapshot.origin());
                statement.setString(4, snapshot.destination());
                statement.setString(5, snapshot.tripType());
                statement.setString(6, snapshot.source());
                statement.setString(7, fare.departureDate());
                statement.setDouble(8, fare.price());
                statement.setString(9, currency);
                statement.setString(10, importedAt);
                inserted += statement.executeUpdate();
            }
        }
        return inserted;
    }

    public long count() throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(COUNT);
                ResultSet rs = statement.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
