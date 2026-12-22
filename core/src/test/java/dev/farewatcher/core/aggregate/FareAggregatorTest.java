package dev.farewatcher.core.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.farewatcher.core.db.Database;
import dev.farewatcher.core.ingest.FarePointRepository;
import dev.farewatcher.core.snapshot.FareRow;
import dev.farewatcher.core.snapshot.Snapshot;

/**
 * M3.1–M3.3 aggregation rules against a seeded SQLite database.
 */
class FareAggregatorTest {

    private static final String ORIGIN = "POA";
    private static final String DEST = "LIS";
    private static final String DEP_A = "2027-09-10";
    private static final String DEP_B = "2027-09-17";
    private static final String DEP_C = "2027-10-01";

    @TempDir
    Path tempDir;

    private Connection connection;
    private FarePointRepository repository;
    private FareAggregator aggregator;

    @BeforeEach
    void setUp() throws Exception {
        connection = Database.open(tempDir.resolve("fare-watcher.db"));
        repository = new FarePointRepository(connection);
        aggregator = new FareAggregator(connection);
        seedHistory();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (connection != null) {
            connection.close();
        }
    }

    /**
     * Seed:
     *
     * <pre>
     * Day 2026-12-10 (two collections same day for DEP_A → daily min 2800):
     *   10:00Z  A=2900  B=3100  C=2700
     *   18:00Z  A=2800  B=3050
     * Day 2026-12-11:
     *   12:00Z  A=2750  B=3000  C=2650
     * Day 2026-12-12:
     *   09:00Z  A=2850  B=2950  C=2800   ← latest day; cheapest latest = C@2800? wait C=2800, B=2950, A=2850 → A
     *           Actually C latest=2800 is cheapest among latest mins.
     * Global min for A is 2750 on 2026-12-11; for C is 2650 on 2026-12-11.
     * </pre>
     */
    private void seedHistory() throws Exception {
        insert(
                Instant.parse("2026-12-10T10:00:00Z"),
                List.of(row(DEP_A, 2900), row(DEP_B, 3100), row(DEP_C, 2700)));
        insert(
                Instant.parse("2026-12-10T18:00:00Z"),
                List.of(row(DEP_A, 2800), row(DEP_B, 3050)));
        insert(
                Instant.parse("2026-12-11T12:00:00Z"),
                List.of(row(DEP_A, 2750), row(DEP_B, 3000), row(DEP_C, 2650)));
        insert(
                Instant.parse("2026-12-12T09:00:00Z"),
                List.of(row(DEP_A, 2850), row(DEP_B, 2950), row(DEP_C, 2800)));
    }

    private void insert(Instant collectedAt, List<FareRow> fares) throws Exception {
        repository.insertSnapshot(
                new Snapshot("1", collectedAt, ORIGIN, DEST, "one_way", "test-seed", "BRL", fares));
    }

    private static FareRow row(String departureDate, double price) {
        return new FareRow(departureDate, price);
    }

    @Test
    void minPerCalendarDayUsesMinimumWhenMultipleCollectionsSameDay() throws Exception {
        List<DailyMinPoint> series =
                aggregator.minPricePerCalendarDay(ORIGIN, DEST, List.of(DEP_A));

        assertEquals(
                List.of(
                        new DailyMinPoint(DEP_A, "2026-12-10", 2800.0, "BRL"),
                        new DailyMinPoint(DEP_A, "2026-12-11", 2750.0, "BRL"),
                        new DailyMinPoint(DEP_A, "2026-12-12", 2850.0, "BRL")),
                series);
    }

    @Test
    void minPerCalendarDayReturnsOneSeriesPerSelectedDeparture() throws Exception {
        List<DailyMinPoint> series =
                aggregator.minPricePerCalendarDay(ORIGIN, DEST, List.of(DEP_A, DEP_B));

        assertEquals(6, series.size());
        assertTrue(series.stream().allMatch(p -> p.departureDate().equals(DEP_A) || p.departureDate().equals(DEP_B)));
        assertEquals(
                2800.0,
                series.stream()
                        .filter(p -> p.departureDate().equals(DEP_A) && p.calendarDay().equals("2026-12-10"))
                        .findFirst()
                        .orElseThrow()
                        .minPrice());
        assertEquals(
                3050.0,
                series.stream()
                        .filter(p -> p.departureDate().equals(DEP_B) && p.calendarDay().equals("2026-12-10"))
                        .findFirst()
                        .orElseThrow()
                        .minPrice());
    }

    @Test
    void minPerCalendarDayEmptySelectionOrUnknownRoute() throws Exception {
        assertTrue(aggregator.minPricePerCalendarDay(ORIGIN, DEST, List.of()).isEmpty());
        assertTrue(aggregator.minPricePerCalendarDay("XXX", DEST, List.of(DEP_A)).isEmpty());
    }

    @Test
    void cheapestDepartureUsesLatestDayMinAmongSelection() throws Exception {
        // Latest day 2026-12-12: A=2850, B=2950, C=2800 → C wins
        Optional<CheapestDeparture> cheapest =
                aggregator.cheapestDeparture(ORIGIN, DEST, List.of(DEP_A, DEP_B, DEP_C));

        assertEquals(
                Optional.of(new CheapestDeparture(DEP_C, 2800.0, "BRL", "2026-12-12")),
                cheapest);
    }

    @Test
    void cheapestDepartureTieBreaksOnEarliestDepartureDate() throws Exception {
        // Only A and a twin with same latest price: insert another departure matching A's latest
        insert(
                Instant.parse("2026-12-12T15:00:00Z"),
                List.of(new FareRow("2027-09-12", 2850.0)));

        Optional<CheapestDeparture> cheapest =
                aggregator.cheapestDeparture(ORIGIN, DEST, List.of(DEP_A, "2027-09-12"));

        assertEquals(DEP_A, cheapest.orElseThrow().departureDate());
        assertEquals(2850.0, cheapest.orElseThrow().price());
        assertEquals("2026-12-12", cheapest.orElseThrow().asOfCalendarDay());
    }

    @Test
    void cheapestDepartureEmptyWhenNoData() throws Exception {
        assertTrue(aggregator.cheapestDeparture(ORIGIN, DEST, List.of("2099-01-01")).isEmpty());
    }

    @Test
    void bestBuyMomentIsCalendarDayOfGlobalMinForSelectedDeparture() throws Exception {
        // DEP_A global min 2750 on 2026-12-11 (not the multi-collection day min 2800)
        Optional<BestBuyMoment> moment = aggregator.bestBuyMoment(ORIGIN, DEST, DEP_A);

        assertEquals(
                Optional.of(new BestBuyMoment(DEP_A, "2026-12-11", 2750.0, "BRL")),
                moment);
    }

    @Test
    void bestBuyMomentPicksEarliestDayWhenGlobalMinRepeats() throws Exception {
        // Repeat DEP_A's global min on a later day; earliest day of the min must win
        insert(
                Instant.parse("2026-12-13T08:00:00Z"),
                List.of(row(DEP_A, 2750)));

        Optional<BestBuyMoment> moment = aggregator.bestBuyMoment(ORIGIN, DEST, DEP_A);

        assertEquals("2026-12-11", moment.orElseThrow().calendarDay());
        assertEquals(2750.0, moment.orElseThrow().minPrice());
    }

    @Test
    void bestBuyMomentScopedToSelectedDepartureNotWholeSelection() throws Exception {
        // Across selection the absolute floor is C@2650, but for DEP_A the answer stays A@2750
        Optional<BestBuyMoment> forA = aggregator.bestBuyMoment(ORIGIN, DEST, DEP_A);
        Optional<BestBuyMoment> forC = aggregator.bestBuyMoment(ORIGIN, DEST, DEP_C);

        assertEquals(2750.0, forA.orElseThrow().minPrice());
        assertEquals(2650.0, forC.orElseThrow().minPrice());
        assertEquals("2026-12-11", forC.orElseThrow().calendarDay());
    }

    @Test
    void bestBuyMomentEmptyWhenNoData() throws Exception {
        assertTrue(aggregator.bestBuyMoment(ORIGIN, DEST, "2099-01-01").isEmpty());
    }

    @Test
    void storedDepartureDatesAreDistinctAndOrdered() throws Exception {
        assertEquals(List.of(DEP_A, DEP_B, DEP_C), aggregator.storedDepartureDates(ORIGIN, DEST));
        assertTrue(aggregator.storedDepartureDates("XXX", DEST).isEmpty());
    }
}
