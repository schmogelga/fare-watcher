package dev.farewatcher.core.snapshot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validates snapshot JSON against schema v1. Consumers (core ingest) must reject
 * invalid payloads; producers must normalize duplicates before writing.
 */
public final class SnapshotValidator {

    private static final String SCHEMA_VERSION = "1";
    private static final String TRIP_TYPE = "one_way";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SnapshotValidator() {}

    public static void validate(String json) {
        try {
            validate(MAPPER.readTree(json));
        } catch (IOException e) {
            throw new SnapshotValidationException(List.of("Invalid JSON: " + e.getMessage()));
        }
    }

    public static void validate(Path path) {
        try {
            validate(MAPPER.readTree(Files.readString(path)));
        } catch (SnapshotValidationException e) {
            throw e;
        } catch (IOException e) {
            throw new SnapshotValidationException(List.of("Unable to read snapshot: " + e.getMessage()));
        }
    }

    public static void validate(InputStream inputStream) {
        try {
            validate(MAPPER.readTree(inputStream));
        } catch (SnapshotValidationException e) {
            throw e;
        } catch (IOException e) {
            throw new SnapshotValidationException(List.of("Invalid JSON: " + e.getMessage()));
        }
    }

    public static void validate(JsonNode root) {
        List<String> errors = new ArrayList<>();
        if (root == null || root.isNull() || !root.isObject()) {
            throw new SnapshotValidationException(List.of("Root must be a JSON object"));
        }

        requireStringLiteral(root, "schema_version", SCHEMA_VERSION, errors);
        requireInstant(root, "collected_at", errors);
        requireNonBlankString(root, "origin", errors);
        requireNonBlankString(root, "destination", errors);
        requireStringLiteral(root, "trip_type", TRIP_TYPE, errors);
        requireNonBlankString(root, "source", errors);
        requireNonBlankString(root, "currency", errors);

        JsonNode fares = root.get("fares");
        if (fares == null || fares.isNull()) {
            errors.add("Missing required field: fares");
        } else if (!fares.isArray()) {
            errors.add("Field 'fares' must be an array");
        } else {
            validateFares(fares, errors);
        }

        if (!errors.isEmpty()) {
            throw new SnapshotValidationException(errors);
        }
    }

    private static void validateFares(JsonNode fares, List<String> errors) {
        Set<String> seenDates = new HashSet<>();
        for (int i = 0; i < fares.size(); i++) {
            JsonNode row = fares.get(i);
            String prefix = "fares[" + i + "]";
            if (row == null || row.isNull() || !row.isObject()) {
                errors.add(prefix + " must be an object");
                continue;
            }

            String departureDate = requireNonBlankString(row, "departure_date", prefix, errors);
            if (departureDate != null) {
                if (!isValidDate(departureDate)) {
                    errors.add(prefix + ".departure_date must be YYYY-MM-DD");
                } else if (!seenDates.add(departureDate)) {
                    errors.add("Duplicate departure_date: " + departureDate);
                }
            }

            JsonNode priceNode = row.get("price");
            if (priceNode == null || priceNode.isNull()) {
                errors.add(prefix + " missing required field: price");
            } else if (!priceNode.isNumber()) {
                errors.add(prefix + ".price must be a number");
            } else if (priceNode.asDouble() < 0) {
                errors.add(prefix + ".price must be non-negative");
            }

            JsonNode currency = row.get("currency");
            if (currency != null && !currency.isNull()) {
                if (!currency.isTextual() || currency.asText().isBlank()) {
                    errors.add(prefix + ".currency must be a non-blank string when present");
                }
            }
        }
    }

    private static void requireStringLiteral(JsonNode root, String field, String expected, List<String> errors) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            errors.add("Missing required field: " + field);
            return;
        }
        if (!node.isTextual()) {
            errors.add("Field '" + field + "' must be a string");
            return;
        }
        if (!expected.equals(node.asText())) {
            errors.add("Field '" + field + "' must be \"" + expected + "\"");
        }
    }

    private static void requireNonBlankString(JsonNode root, String field, List<String> errors) {
        requireNonBlankString(root, field, null, errors);
    }

    private static String requireNonBlankString(
            JsonNode root, String field, String prefix, List<String> errors) {
        String label = prefix == null ? field : prefix + "." + field;
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            errors.add("Missing required field: " + label);
            return null;
        }
        if (!node.isTextual()) {
            errors.add("Field '" + label + "' must be a string");
            return null;
        }
        String value = node.asText();
        if (value.isBlank()) {
            errors.add("Field '" + label + "' must be non-blank");
            return null;
        }
        return value;
    }

    private static void requireInstant(JsonNode root, String field, List<String> errors) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            errors.add("Missing required field: " + field);
            return;
        }
        if (!node.isTextual()) {
            errors.add("Field '" + field + "' must be a string");
            return;
        }
        try {
            Instant.parse(node.asText());
        } catch (DateTimeParseException e) {
            errors.add("Field '" + field + "' must be an ISO-8601 instant");
        }
    }

    private static boolean isValidDate(String value) {
        try {
            LocalDate.parse(value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
