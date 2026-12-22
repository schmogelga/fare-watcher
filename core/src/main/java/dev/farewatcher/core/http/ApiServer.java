package dev.farewatcher.core.http;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.Objects;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpServer;

import dev.farewatcher.core.aggregate.FareAggregator;
import dev.farewatcher.core.db.CollectTimeRepository;
import dev.farewatcher.core.db.Database;
import dev.farewatcher.core.db.TrackedRouteRepository;
import dev.farewatcher.core.ingest.FareCollectionQuery;
import dev.farewatcher.core.ingest.FarePointRepository;

/**
 * Localhost Core HTTP API (M4) built on JDK {@link HttpServer}.
 *
 * <p>Routes:
 * <ul>
 *   <li>{@code GET /health} — liveness
 *   <li>{@code GET /v1/fares/history} — series + cheapest departure + best-buy moments
 *   <li>{@code GET /v1/fares/departures} — distinct stored departure dates for a route
 *   <li>{@code GET /v1/airports} — IATA + city catalog, optional {@code q} filter
 *   <li>{@code GET /v1/collections} — stored fare collections, optional route filter
 *   <li>{@code GET /v1/collections/rows} — fare points for one collection identity
 *   <li>{@code DELETE /v1/collections} — delete one snapshot identity
 *   <li>{@code DELETE /v1/fares} — delete one route's prices, or all fare prices
 *   <li>{@code POST /v1/collect} — start scraper CLI, then import the snapshot
 *   <li>{@code POST /v1/import} — import every JSON snapshot currently in incoming/
 *   <li>{@code GET|POST|DELETE /v1/tracked-routes} — list, register, or delete one tracked route
 *   <li>{@code GET /v1/collect-runs} — Collect runs with scraper logs, including after tracking is deleted
 *   <li>{@code GET|POST|PATCH|DELETE /v1/collect-times} — list, add, edit, or remove Collect times for one tracking
 *   <li>{@code GET /openapi.yaml} — checked-in OpenAPI document
 * </ul>
 */
public final class ApiServer implements AutoCloseable {

    private final ApiConfig config;
    private final Connection connection;
    private final HttpServer httpServer;
    private final Path openApiPath;
    private final TrackedCollectScheduler scheduler;

    private ApiServer(
            ApiConfig config,
            Connection connection,
            HttpServer httpServer,
            Path openApiPath,
            TrackedCollectScheduler scheduler) {
        this.config = config;
        this.connection = connection;
        this.httpServer = httpServer;
        this.openApiPath = openApiPath;
        this.scheduler = scheduler;
    }

    /**
     * Opens SQLite, binds the HTTP server, and starts accepting connections.
     *
     * <p>HTTP tests use this entry so a wall-clock Collect time cannot start Collect during CI
     * and Collect retries do not sleep the real 20-second and 60-second waits.
     * Production {@code serve} uses {@link #startServing}.
     *
     * @param openApiPath path to the checked-in OpenAPI YAML (may be missing → 404 on that route)
     */
    public static ApiServer start(ApiConfig config, Path openApiPath) throws IOException {
        return start(config, openApiPath, null);
    }

    /**
     * Same as {@link #start}, and also Collects each registered route at that route's saved
     * Collect times (default 10:00 and 16:00 America/Sao_Paulo) while the process stays up.
     */
    public static ApiServer startServing(ApiConfig config, Path openApiPath) throws IOException {
        return start(
                config,
                openApiPath,
                SystemScheduleClock.system(),
                ThreadCollectRetryWaiter.INSTANCE);
    }

    static ApiServer start(ApiConfig config, Path openApiPath, ScheduleClock clock) throws IOException {
        return start(config, openApiPath, clock, ImmediateCollectRetryWaiter.INSTANCE);
    }

    static ApiServer start(
            ApiConfig config,
            Path openApiPath,
            ScheduleClock clock,
            CollectRetryWaiter retryWaiter)
            throws IOException {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(retryWaiter, "retryWaiter");
        Connection connection;
        try {
            connection = Database.open(config.dbPath());
        } catch (Exception e) {
            throw new IOException("Unable to open database at " + config.dbPath(), e);
        }

        InetSocketAddress address = new InetSocketAddress(config.host(), config.port());
        HttpServer httpServer = HttpServer.create(address, 0);
        FareAggregator aggregator = new FareAggregator(connection);
        FareCollectionQuery collections = new FareCollectionQuery(connection);
        FarePointRepository farePoints = new FarePointRepository(connection);

        httpServer.createContext("/health", exchange -> {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                HttpResponses.methodNotAllowed(exchange);
                return;
            }
            HttpResponses.json(exchange, 200, ApiJson.health());
        });
        httpServer.createContext("/v1/fares/history", new FareHistoryHandler(aggregator));
        httpServer.createContext("/v1/fares/departures", new FareDeparturesHandler(aggregator));
        httpServer.createContext("/v1/airports", new AirportsHandler(connection));
        httpServer.createContext("/v1/collections", new CollectionsHandler(collections, farePoints));
        httpServer.createContext("/v1/collections/rows", new CollectionRowsHandler(collections));
        httpServer.createContext("/v1/fares", new FaresDeleteHandler(farePoints));
        Object ingestLock = new Object();
        CollectSettings collectSettings = config.collectSettings();
        CollectService collectService =
                new CollectService(connection, collectSettings, ingestLock, retryWaiter);
        httpServer.createContext("/v1/collect", new CollectHandler(collectService));
        httpServer.createContext(
                "/v1/import",
                new ImportHandler(new IncomingImportService(connection, collectSettings, ingestLock)));
        CollectTimeRepository collectTimeRepository = new CollectTimeRepository(connection);
        TrackedRouteRepository trackedRouteRepository = new TrackedRouteRepository(connection);
        TrackedCollectScheduler scheduler = null;
        if (clock != null) {
            scheduler =
                    new TrackedCollectScheduler(
                            collectService,
                            trackedRouteRepository,
                            collectTimeRepository,
                            ingestLock,
                            clock);
        }
        TrackedCollectScheduler runningScheduler = scheduler;
        Runnable scheduleChanged = runningScheduler == null ? null : runningScheduler::timesChanged;
        httpServer.createContext(
                "/v1/tracked-routes",
                new TrackedRoutesHandler(connection, ingestLock, scheduleChanged));
        httpServer.createContext("/v1/collect-runs", new CollectRunsHandler(connection));
        httpServer.createContext(
                "/v1/collect-times",
                new CollectTimesHandler(
                        collectTimeRepository,
                        trackedRouteRepository,
                        ingestLock,
                        scheduleChanged));
        httpServer.createContext("/openapi.yaml", exchange -> {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                HttpResponses.methodNotAllowed(exchange);
                return;
            }
            if (openApiPath == null || !Files.isRegularFile(openApiPath)) {
                HttpResponses.notFound(exchange);
                return;
            }
            String yaml = Files.readString(openApiPath, StandardCharsets.UTF_8);
            HttpResponses.text(exchange, 200, "application/yaml; charset=utf-8", yaml);
        });

        httpServer.setExecutor(Executors.newCachedThreadPool());
        httpServer.start();
        if (scheduler != null) {
            scheduler.start();
        }
        return new ApiServer(config, connection, httpServer, openApiPath, scheduler);
    }

    public ApiConfig config() {
        return config;
    }

    /** Actual bound address after start (port may be ephemeral if {@code port == 0}). */
    public InetSocketAddress boundAddress() {
        return httpServer.getAddress();
    }

    public int boundPort() {
        return httpServer.getAddress().getPort();
    }

    public Path openApiPath() {
        return openApiPath;
    }

    @Override
    public void close() throws IOException {
        if (scheduler != null) {
            scheduler.close();
        }
        httpServer.stop(0);
        try {
            connection.close();
        } catch (Exception e) {
            throw new IOException("Failed to close database connection", e);
        }
    }
}
