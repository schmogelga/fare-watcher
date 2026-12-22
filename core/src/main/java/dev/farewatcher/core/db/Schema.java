package dev.farewatcher.core.db;

/**
 * SQLite DDL for raw fare points (M2), the airport catalog (C1), and tracked routes (T1).
 *
 * <p>Fare-points idempotent key: one observation per source/route/trip/collection
 * instant/departure. Re-import of the same logical snapshot therefore inserts zero new rows.
 *
 * <p>Tracked routes store origin, destination, and the inclusive departure window that was
 * registered. The same origin-destination pair may appear more than once with different
 * windows. The stored window stays on those calendar dates.
 */
public final class Schema {

    public static final String FARE_POINTS = """
            CREATE TABLE IF NOT EXISTS fare_points (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              schema_version TEXT NOT NULL,
              collected_at TEXT NOT NULL,
              origin TEXT NOT NULL,
              destination TEXT NOT NULL,
              trip_type TEXT NOT NULL,
              source TEXT NOT NULL,
              departure_date TEXT NOT NULL,
              price REAL NOT NULL,
              currency TEXT NOT NULL,
              imported_at TEXT NOT NULL,
              UNIQUE (source, origin, destination, trip_type, collected_at, departure_date)
            )
            """;

    public static final String FARE_POINTS_ROUTE_INDEX = """
            CREATE INDEX IF NOT EXISTS idx_fare_points_route_departure
              ON fare_points (origin, destination, departure_date)
            """;

    public static final String AIRPORTS = """
            CREATE TABLE IF NOT EXISTS airports (
              iata TEXT PRIMARY KEY,
              city TEXT NOT NULL
            )
            """;

    public static final String TRACKED_ROUTES = """
            CREATE TABLE IF NOT EXISTS tracked_routes (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              origin TEXT NOT NULL,
              destination TEXT NOT NULL,
              from_date TEXT NOT NULL,
              to_date TEXT NOT NULL,
              created_at TEXT NOT NULL
            )
            """;

    private Schema() {}
}
