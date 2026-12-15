package dev.farewatcher.core.snapshot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Validates then maps snapshot JSON into a {@link Snapshot}.
 */
public final class SnapshotParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SnapshotParser() {}

    public static Snapshot parse(Path path) {
        try {
            return parse(MAPPER.readTree(Files.readString(path)));
        } catch (SnapshotValidationException e) {
            throw e;
        } catch (IOException e) {
            throw new SnapshotValidationException(List.of("Unable to read snapshot: " + e.getMessage()));
        }
    }

    public static Snapshot parse(InputStream inputStream) {
        try {
            return parse(MAPPER.readTree(inputStream));
        } catch (SnapshotValidationException e) {
            throw e;
        } catch (IOException e) {
            throw new SnapshotValidationException(List.of("Invalid JSON: " + e.getMessage()));
        }
    }

    public static Snapshot parse(String json) {
        try {
            return parse(MAPPER.readTree(json));
        } catch (IOException e) {
            throw new SnapshotValidationException(List.of("Invalid JSON: " + e.getMessage()));
        }
    }

    public static Snapshot parse(JsonNode root) {
        SnapshotValidator.validate(root);

        String rootCurrency = root.get("currency").asText();
        List<FareRow> fares = new ArrayList<>();
        for (JsonNode row : root.get("fares")) {
            String departureDate = row.get("departure_date").asText();
            double price = row.get("price").asDouble();
            JsonNode currencyNode = row.get("currency");
            String currency = currencyNode != null && !currencyNode.isNull() && currencyNode.isTextual()
                    ? currencyNode.asText()
                    : rootCurrency;
            fares.add(new FareRow(departureDate, price, currency));
        }

        return new Snapshot(
                root.get("schema_version").asText(),
                Instant.parse(root.get("collected_at").asText()),
                root.get("origin").asText(),
                root.get("destination").asText(),
                root.get("trip_type").asText(),
                root.get("source").asText(),
                rootCurrency,
                fares);
    }
}
