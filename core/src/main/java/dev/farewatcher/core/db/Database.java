package dev.farewatcher.core.db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Opens SQLite and applies the raw fare-points schema.
 */
public final class Database {

    private Database() {}

    public static Connection open(Path dbPath) throws SQLException {
        Path absolute = dbPath.toAbsolutePath();
        Path parent = absolute.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (Exception e) {
                throw new SQLException("Unable to create database directory: " + parent, e);
            }
        }
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + absolute);
        migrate(connection);
        return connection;
    }

    public static void migrate(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(Schema.FARE_POINTS);
            statement.execute(Schema.FARE_POINTS_ROUTE_INDEX);
        }
    }
}
