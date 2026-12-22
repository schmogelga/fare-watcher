package dev.farewatcher.core.aggregate;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Aggregation rules over raw {@code fare_points} (M3). Exposed by the Core HTTP API (M4).
 *
 * <h2>Definitions</h2>
 * <ul>
 *   <li><b>M3.1 Min-per-calendar-day series</b> — for each selected {@code departure_date}, one
 *       point per UTC calendar day of {@code collected_at}, using {@code MIN(price)} that day.
 *   <li><b>M3.2 Cheapest departure</b> — among selected departures, the one whose <em>latest</em>
 *       calendar-day min price is lowest. Ties break on lexicographically earliest
 *       {@code departure_date}.
 *   <li><b>M3.3 Best buy moment</b> — for one selected departure, the UTC calendar day of the
 *       <em>global</em> minimum price in history (earliest such day if the min repeats). Not
 *       across the whole selection.
 * </ul>
 *
 * <p>Calendar days are UTC prefixes of ISO-8601 {@code collected_at} ({@code YYYY-MM-DD}).
 */
public final class FareAggregator {

    private final Connection connection;

    public FareAggregator(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    /**
     * Min price per UTC calendar day for each selected departure on a route.
     *
     * @return points ordered by {@code departure_date}, then {@code calendar_day}
     */
    public List<DailyMinPoint> minPricePerCalendarDay(
            String origin, String destination, Collection<String> departureDates) throws SQLException {
        Set<String> dates = normalizeDepartureDates(departureDates);
        if (dates.isEmpty()) {
            return List.of();
        }

        String sql =
                """
                SELECT departure_date,
                       substr(collected_at, 1, 10) AS calendar_day,
                       MIN(price) AS min_price,
                       MIN(currency) AS currency
                FROM fare_points
                WHERE origin = ?
                  AND destination = ?
                  AND departure_date IN (%s)
                GROUP BY departure_date, calendar_day
                ORDER BY departure_date, calendar_day
                """
                        .formatted(placeholders(dates.size()));

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindRouteAndDates(statement, origin, destination, dates);
            try (ResultSet rs = statement.executeQuery()) {
                List<DailyMinPoint> points = new ArrayList<>();
                while (rs.next()) {
                    points.add(
                            new DailyMinPoint(
                                    rs.getString("departure_date"),
                                    rs.getString("calendar_day"),
                                    rs.getDouble("min_price"),
                                    rs.getString("currency")));
                }
                return List.copyOf(points);
            }
        }
    }

    /**
     * Cheapest selected departure by latest calendar-day min price.
     *
     * @return empty when no matching rows
     */
    public Optional<CheapestDeparture> cheapestDeparture(
            String origin, String destination, Collection<String> departureDates) throws SQLException {
        Set<String> dates = normalizeDepartureDates(departureDates);
        if (dates.isEmpty()) {
            return Optional.empty();
        }

        String sql =
                """
                WITH daily AS (
                  SELECT departure_date,
                         substr(collected_at, 1, 10) AS calendar_day,
                         MIN(price) AS min_price,
                         MIN(currency) AS currency
                  FROM fare_points
                  WHERE origin = ?
                    AND destination = ?
                    AND departure_date IN (%s)
                  GROUP BY departure_date, calendar_day
                ),
                latest AS (
                  SELECT departure_date, MAX(calendar_day) AS latest_day
                  FROM daily
                  GROUP BY departure_date
                )
                SELECT d.departure_date, d.min_price, d.currency, d.calendar_day
                FROM daily d
                INNER JOIN latest l
                  ON d.departure_date = l.departure_date
                 AND d.calendar_day = l.latest_day
                ORDER BY d.min_price ASC, d.departure_date ASC
                LIMIT 1
                """
                        .formatted(placeholders(dates.size()));

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindRouteAndDates(statement, origin, destination, dates);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(
                        new CheapestDeparture(
                                rs.getString("departure_date"),
                                rs.getDouble("min_price"),
                                rs.getString("currency"),
                                rs.getString("calendar_day")));
            }
        }
    }

    /**
     * Distinct stored {@code departure_date} values for a route, ordered ascending.
     *
     * @return empty when the route has no fare points
     */
    public List<String> storedDepartureDates(String origin, String destination) throws SQLException {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");

        String sql =
                """
                SELECT DISTINCT departure_date
                FROM fare_points
                WHERE origin = ?
                  AND destination = ?
                ORDER BY departure_date
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, origin);
            statement.setString(2, destination);
            try (ResultSet rs = statement.executeQuery()) {
                List<String> dates = new ArrayList<>();
                while (rs.next()) {
                    dates.add(rs.getString("departure_date"));
                }
                return List.copyOf(dates);
            }
        }
    }

    /**
     * Best buy moment for one selected departure: UTC calendar day of the global min price.
     *
     * @return empty when no matching rows
     */
    public Optional<BestBuyMoment> bestBuyMoment(String origin, String destination, String departureDate)
            throws SQLException {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(departureDate, "departureDate");

        String sql =
                """
                WITH daily AS (
                  SELECT substr(collected_at, 1, 10) AS calendar_day,
                         MIN(price) AS min_price,
                         MIN(currency) AS currency
                  FROM fare_points
                  WHERE origin = ?
                    AND destination = ?
                    AND departure_date = ?
                  GROUP BY calendar_day
                )
                SELECT calendar_day, min_price, currency
                FROM daily
                WHERE min_price = (SELECT MIN(min_price) FROM daily)
                ORDER BY calendar_day ASC
                LIMIT 1
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, origin);
            statement.setString(2, destination);
            statement.setString(3, departureDate);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(
                        new BestBuyMoment(
                                departureDate,
                                rs.getString("calendar_day"),
                                rs.getDouble("min_price"),
                                rs.getString("currency")));
            }
        }
    }

    private static Set<String> normalizeDepartureDates(Collection<String> departureDates) {
        Objects.requireNonNull(departureDates, "departureDates");
        Set<String> dates = new LinkedHashSet<>();
        for (String date : departureDates) {
            Objects.requireNonNull(date, "departureDate");
            dates.add(date);
        }
        return dates;
    }

    private static String placeholders(int count) {
        return String.join(", ", java.util.Collections.nCopies(count, "?"));
    }

    private static void bindRouteAndDates(
            PreparedStatement statement, String origin, String destination, Set<String> dates)
            throws SQLException {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        statement.setString(1, origin);
        statement.setString(2, destination);
        int index = 3;
        for (String date : dates) {
            statement.setString(index++, date);
        }
    }
}
