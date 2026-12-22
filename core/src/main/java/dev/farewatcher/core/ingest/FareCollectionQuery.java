package dev.farewatcher.core.ingest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Lists stored fare collections grouped by snapshot identity (R1).
 */
public final class FareCollectionQuery {

    private static final String SELECT_ALL = """
            SELECT source, origin, destination, trip_type, collected_at, departure_date
            FROM fare_points
            ORDER BY collected_at DESC, origin, destination, source, trip_type, departure_date
            """;

    private static final String SELECT_ROUTE = """
            SELECT source, origin, destination, trip_type, collected_at, departure_date
            FROM fare_points
            WHERE origin = ?
              AND destination = ?
            ORDER BY collected_at DESC, origin, destination, source, trip_type, departure_date
            """;

    private final Connection connection;

    public FareCollectionQuery(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    /**
     * @param origin null to list every route; otherwise the IATA origin to keep
     * @param destination null to list every route; otherwise the IATA destination to keep
     * @return collections newest {@code collected_at} first; departure dates ascending
     */
    public List<FareCollectionSummary> list(String origin, String destination) throws SQLException {
        boolean filterRoute = origin != null && destination != null;
        String sql = filterRoute ? SELECT_ROUTE : SELECT_ALL;
        Map<CollectionKey, Accumulator> grouped = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (filterRoute) {
                statement.setString(1, origin);
                statement.setString(2, destination);
            }
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    CollectionKey key =
                            new CollectionKey(
                                    rs.getString("source"),
                                    rs.getString("origin"),
                                    rs.getString("destination"),
                                    rs.getString("trip_type"),
                                    rs.getString("collected_at"));
                    grouped.computeIfAbsent(key, ignored -> new Accumulator())
                            .add(rs.getString("departure_date"));
                }
            }
        }

        List<FareCollectionSummary> collections = new ArrayList<>();
        for (Map.Entry<CollectionKey, Accumulator> entry : grouped.entrySet()) {
            CollectionKey key = entry.getKey();
            Accumulator rows = entry.getValue();
            collections.add(
                    new FareCollectionSummary(
                            key.origin(),
                            key.destination(),
                            key.collectedAt(),
                            key.source(),
                            key.tripType(),
                            rows.priceCount,
                            rows.departureDates));
        }
        return List.copyOf(collections);
    }

    private record CollectionKey(
            String source, String origin, String destination, String tripType, String collectedAt) {}

    private static final class Accumulator {
        private int priceCount;
        private final List<String> departureDates = new ArrayList<>();

        private void add(String departureDate) {
            priceCount++;
            if (!departureDates.contains(departureDate)) {
                departureDates.add(departureDate);
            }
        }
    }
}
