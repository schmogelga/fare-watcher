package dev.farewatcher.core.snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class FareProducerRulesTest {

    @Test
    void keepsMinimumPricePerDepartureDate() {
        List<FareRow> input = List.of(
                new FareRow("2027-09-10", 2890.5),
                new FareRow("2027-09-17", 3120.0),
                new FareRow("2027-09-10", 2700.0),
                new FareRow("2027-09-10", 2800.0));

        List<FareRow> normalized = FareProducerRules.onePricePerDepartureDate(input);

        assertEquals(
                List.of(
                        new FareRow("2027-09-10", 2700.0),
                        new FareRow("2027-09-17", 3120.0)),
                normalized);
    }

    @Test
    void normalizedOutputIsAcceptedByValidator() {
        List<FareRow> input = List.of(
                new FareRow("2027-09-10", 2890.5),
                new FareRow("2027-09-10", 2700.0));

        List<FareRow> normalized = FareProducerRules.onePricePerDepartureDate(input);

        StringBuilder faresJson = new StringBuilder();
        for (int i = 0; i < normalized.size(); i++) {
            FareRow row = normalized.get(i);
            if (i > 0) {
                faresJson.append(',');
            }
            faresJson
                    .append("{\"departure_date\":\"")
                    .append(row.departureDate())
                    .append("\",\"price\":")
                    .append(row.price())
                    .append('}');
        }

        String snapshot = """
                {
                  "schema_version": "1",
                  "collected_at": "2026-12-15T14:30:00Z",
                  "origin": "POA",
                  "destination": "LIS",
                  "trip_type": "one_way",
                  "source": "playwright-generic",
                  "currency": "BRL",
                  "fares": [%s]
                }
                """.formatted(faresJson);

        SnapshotValidator.validate(snapshot);
    }
}
