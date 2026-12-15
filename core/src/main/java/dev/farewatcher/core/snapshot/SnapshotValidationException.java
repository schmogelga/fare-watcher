package dev.farewatcher.core.snapshot;

import java.util.List;

/**
 * Thrown when a snapshot fails schema v1 validation.
 */
public final class SnapshotValidationException extends RuntimeException {

    private final List<String> errors;

    public SnapshotValidationException(List<String> errors) {
        super(formatMessage(errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }

    private static String formatMessage(List<String> errors) {
        if (errors == null || errors.isEmpty()) {
            return "Snapshot validation failed";
        }
        if (errors.size() == 1) {
            return "Snapshot validation failed: " + errors.get(0);
        }
        return "Snapshot validation failed (" + errors.size() + " errors): " + String.join("; ", errors);
    }
}
