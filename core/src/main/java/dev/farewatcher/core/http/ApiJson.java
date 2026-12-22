package dev.farewatcher.core.http;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import dev.farewatcher.core.aggregate.BestBuyMoment;
import dev.farewatcher.core.aggregate.CheapestDeparture;
import dev.farewatcher.core.aggregate.DailyMinPoint;
import dev.farewatcher.core.db.AirportCatalog;
import dev.farewatcher.core.db.CollectRun;
import dev.farewatcher.core.db.CollectTimes;
import dev.farewatcher.core.db.TrackedRoute;
import dev.farewatcher.core.ingest.FareCollectionRow;
import dev.farewatcher.core.ingest.FareCollectionSummary;
import dev.farewatcher.core.ingest.IncomingImportResult;

/**
 * Jackson helpers and response maps for the Core HTTP API.
 */
final class ApiJson {

    static final ObjectMapper MAPPER = new ObjectMapper().disable(SerializationFeature.INDENT_OUTPUT);

    private ApiJson() {}

    static Map<String, Object> health() {
        return Map.of("status", "ok");
    }

    static Map<String, Object> historyResponse(
            String origin,
            String destination,
            List<String> departureDates,
            List<DailyMinPoint> series,
            Optional<CheapestDeparture> cheapest,
            List<BestBuyMoment> bestBuys) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("origin", origin);
        body.put("destination", destination);
        body.put("departure_dates", List.copyOf(departureDates));
        body.put("series", series.stream().map(ApiJson::seriesPoint).toList());
        body.put("cheapest_departure", cheapest.map(ApiJson::cheapest).orElse(null));
        body.put("best_buy_moments", bestBuys.stream().map(ApiJson::bestBuy).toList());
        return body;
    }

    static Map<String, Object> departuresResponse(
            String origin, String destination, List<String> departureDates) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("origin", origin);
        body.put("destination", destination);
        body.put("departure_dates", List.copyOf(departureDates));
        return body;
    }

    static Map<String, Object> collectionRowsResponse(
            String source,
            String origin,
            String destination,
            String tripType,
            String collectedAt,
            List<FareCollectionRow> rows) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", source);
        body.put("origin", origin);
        body.put("destination", destination);
        body.put("trip_type", tripType);
        body.put("collected_at", collectedAt);
        body.put("rows", rows.stream().map(ApiJson::collectionRow).toList());
        return body;
    }

    static Map<String, Object> collectionsResponse(List<FareCollectionSummary> collections) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(
                "collections",
                collections.stream().map(ApiJson::collection).toList());
        return body;
    }

    static Map<String, Object> collectTimesResponse(long trackedRouteId, List<String> times) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tracked_route_id", trackedRouteId);
        body.put("timezone", CollectTimes.ZONE.getId());
        body.put("times", List.copyOf(times));
        return body;
    }

    static Map<String, Object> trackedRoutesResponse(List<TrackedRoute> routes) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tracked_routes", routes.stream().map(ApiJson::trackedRoute).toList());
        return body;
    }

    static Map<String, Object> collectRunsResponse(long trackedRouteId, List<CollectRun> runs) {
        return collectRunsResponse(Long.valueOf(trackedRouteId), runs);
    }

    static Map<String, Object> collectRunsResponse(Long trackedRouteId, List<CollectRun> runs) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tracked_route_id", trackedRouteId);
        body.put("runs", runs.stream().map(ApiJson::collectRun).toList());
        return body;
    }

    static Map<String, Object> deletedTrackedRoute(long id, int deletedRows) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("deleted_rows", deletedRows);
        return body;
    }

    static Map<String, Object> collectRun(CollectRun run) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", run.id());
        body.put("origin", run.origin());
        body.put("destination", run.destination());
        body.put("from_date", run.fromDate());
        body.put("to_date", run.toDate());
        body.put("trigger", run.trigger());
        body.put("status", run.status());
        body.put("started_at", run.startedAt());
        body.put("finished_at", run.finishedAt());
        body.put("collected_at", run.collectedAt());
        body.put("error", run.error());
        body.put("scraper_log", run.scraperLog() == null ? "" : run.scraperLog());
        return body;
    }

    static Map<String, Object> trackedRoute(TrackedRoute route) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", route.id());
        body.put("origin", route.origin());
        body.put("destination", route.destination());
        body.put("from_date", route.fromDate());
        body.put("to_date", route.toDate());
        body.put("created_at", route.createdAt());
        return body;
    }

    static Map<String, Object> airportsResponse(List<AirportCatalog.Airport> airports) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(
                "airports",
                airports.stream()
                        .map(
                                airport -> {
                                    Map<String, Object> row = new LinkedHashMap<>();
                                    row.put("iata", airport.iata());
                                    row.put("city", airport.city());
                                    return row;
                                })
                        .toList());
        return body;
    }

    static Map<String, Object> collectImported(CollectService.CollectOutcome outcome) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "imported");
        body.put("origin", outcome.origin());
        body.put("destination", outcome.destination());
        body.put("from_date", outcome.fromDate());
        body.put("to_date", outcome.toDate());
        body.put("inserted_rows", outcome.importResult().insertedRows());
        body.put("snapshot", outcome.importResult().destinationFile().toString());
        return body;
    }

    static Map<String, Object> collectQuarantined(CollectService.CollectOutcome outcome) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "snapshot validation failed");
        body.put("status", "quarantined");
        body.put("origin", outcome.origin());
        body.put("destination", outcome.destination());
        body.put("from_date", outcome.fromDate());
        body.put("to_date", outcome.toDate());
        body.put("snapshot", outcome.importResult().destinationFile().toString());
        body.put("errors", outcome.importResult().errors());
        return body;
    }

    static Map<String, Object> incomingImported(IncomingImportResult result) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "imported");
        body.put("imported_files", result.importedFiles());
        body.put("inserted_rows", result.insertedRows());
        body.put("quarantined_files", result.quarantinedFiles());
        return body;
    }

    static Map<String, Object> deletedRows(int deletedRows) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deleted_rows", deletedRows);
        return body;
    }

    static Map<String, Object> error(String message) {
        return Map.of("error", message);
    }

    private static Map<String, Object> collectionRow(FareCollectionRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("departure_date", row.departureDate());
        map.put("price", row.price());
        map.put("currency", row.currency());
        return map;
    }

    private static Map<String, Object> collection(FareCollectionSummary summary) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("origin", summary.origin());
        map.put("destination", summary.destination());
        map.put("collected_at", summary.collectedAt());
        map.put("source", summary.source());
        map.put("trip_type", summary.tripType());
        map.put("price_count", summary.priceCount());
        map.put("departure_dates", summary.departureDates());
        return map;
    }

    private static Map<String, Object> seriesPoint(DailyMinPoint point) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("departure_date", point.departureDate());
        map.put("calendar_day", point.calendarDay());
        map.put("min_price", point.minPrice());
        map.put("currency", point.currency());
        return map;
    }

    private static Map<String, Object> cheapest(CheapestDeparture value) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("departure_date", value.departureDate());
        map.put("price", value.price());
        map.put("currency", value.currency());
        map.put("as_of_calendar_day", value.asOfCalendarDay());
        return map;
    }

    private static Map<String, Object> bestBuy(BestBuyMoment value) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("departure_date", value.departureDate());
        map.put("calendar_day", value.calendarDay());
        map.put("min_price", value.minPrice());
        map.put("currency", value.currency());
        return map;
    }

}
