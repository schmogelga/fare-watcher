package dev.farewatcher.core.http;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Runtime settings for the localhost Core HTTP API (M4).
 *
 * <p>Default bind address is loopback only ({@code 127.0.0.1}). Non-loopback hosts require an
 * explicit {@code --host} override.
 */
public final class ApiConfig {

    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 8080;

    private final String host;
    private final int port;
    private final Path dbPath;
    private final CollectSettings collectSettings;

    public ApiConfig(String host, int port, Path dbPath) {
        this(host, port, dbPath, CollectSettings.defaults());
    }

    public ApiConfig(String host, int port, Path dbPath, CollectSettings collectSettings) {
        // port 0 = ephemeral (tests); 1–65535 otherwise
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("port out of range: " + port);
        }
        this.host = Objects.requireNonNull(host, "host");
        this.port = port;
        this.dbPath = Objects.requireNonNull(dbPath, "dbPath");
        this.collectSettings = Objects.requireNonNull(collectSettings, "collectSettings");
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public Path dbPath() {
        return dbPath;
    }

    public CollectSettings collectSettings() {
        return collectSettings;
    }
}
