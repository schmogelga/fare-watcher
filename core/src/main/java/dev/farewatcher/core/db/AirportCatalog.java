package dev.farewatcher.core.db;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Local airport catalog (C1): IATA code + city, seeded from a checked-in resource.
 *
 * <p>Seed uses {@code INSERT OR IGNORE} so reopening the database does not duplicate rows.
 */
public final class AirportCatalog {

    public static final String SEED_RESOURCE = "/airports-seed.json";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String INSERT_OR_IGNORE =
            "INSERT OR IGNORE INTO airports (iata, city) VALUES (?, ?)";

    private AirportCatalog() {}

    /**
     * Loads the checked-in seed list from the classpath.
     */
    public static List<Airport> loadSeed() {
        try (InputStream in = AirportCatalog.class.getResourceAsStream(SEED_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing airport seed resource: " + SEED_RESOURCE);
            }
            List<Airport> airports = MAPPER.readValue(in, new TypeReference<List<Airport>>() {});
            validateSeed(airports);
            return List.copyOf(airports);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read airport seed: " + SEED_RESOURCE, e);
        }
    }

    /**
     * Lists catalog rows ordered by IATA. When {@code query} is non-blank, keeps rows whose
     * IATA or city contains the query, case-insensitively.
     */
    public static List<Airport> list(Connection connection, String query) throws SQLException {
        Objects.requireNonNull(connection, "connection");
        String needle = query == null ? "" : query.trim();
        String sql =
                needle.isEmpty()
                        ? "SELECT iata, city FROM airports ORDER BY iata"
                        : """
                          SELECT iata, city FROM airports
                          WHERE LOWER(iata) LIKE ? OR LOWER(city) LIKE ?
                          ORDER BY iata
                          """;
        List<Airport> airports = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (!needle.isEmpty()) {
                String pattern = "%" + needle.toLowerCase(Locale.ROOT) + "%";
                statement.setString(1, pattern);
                statement.setString(2, pattern);
            }
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    airports.add(new Airport(rs.getString("iata"), rs.getString("city")));
                }
            }
        }
        return List.copyOf(airports);
    }

    /**
     * Inserts seed rows that are not already present. Existing IATA codes are left unchanged.
     *
     * @return number of newly inserted rows
     */
    public static int seed(Connection connection) throws SQLException {
        Objects.requireNonNull(connection, "connection");
        List<Airport> airports = loadSeed();
        int inserted = 0;
        try (PreparedStatement statement = connection.prepareStatement(INSERT_OR_IGNORE)) {
            for (Airport airport : airports) {
                statement.setString(1, airport.iata());
                statement.setString(2, airport.city());
                inserted += statement.executeUpdate();
            }
        }
        return inserted;
    }

    static void validateSeed(List<Airport> airports) {
        if (airports == null || airports.isEmpty()) {
            throw new IllegalStateException("Airport seed must contain at least one row");
        }
        Set<String> seen = new HashSet<>();
        for (Airport airport : airports) {
            if (airport == null) {
                throw new IllegalStateException("Airport seed contains a null row");
            }
            String iata = airport.iata();
            String city = airport.city();
            if (iata == null || !iata.equals(iata.toUpperCase(Locale.ROOT)) || !iata.matches("[A-Z]{3}")) {
                throw new IllegalStateException("Airport seed IATA must be 3 uppercase letters: " + iata);
            }
            if (city == null || city.isBlank()) {
                throw new IllegalStateException("Airport seed city must be non-blank for " + iata);
            }
            if (!seen.add(iata)) {
                throw new IllegalStateException("Duplicate IATA in airport seed: " + iata);
            }
        }
    }

    /**
     * One catalog row: IATA code and city.
     */
    public record Airport(String iata, String city) {}
}
