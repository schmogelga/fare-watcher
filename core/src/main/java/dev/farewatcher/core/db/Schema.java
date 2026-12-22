package dev.farewatcher.core.db;

/**
 * SQLite DDL for raw fare points (M2) and the airport catalog (C1).
 *
 * <p>Fare-points idempotent key: one observation per source/route/trip/collection
 * instant/departure. Re-import of the same logical snapshot therefore inserts zero new rows.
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

    private Schema() {}
}
