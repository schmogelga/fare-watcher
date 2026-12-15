package dev.farewatcher.core.snapshot;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;

import org.junit.jupiter.api.Test;

class SnapshotValidatorTest {

    @Test
    void validFixturePasses() {
        assertDoesNotThrow(() -> SnapshotValidator.validate(fixture("snapshot-v1-valid.json")));
    }

    @Test
    void missingCurrencyFails() {
        SnapshotValidationException ex = assertThrows(
                SnapshotValidationException.class,
                () -> SnapshotValidator.validate(fixture("snapshot-v1-invalid-missing-currency.json")));
        assertTrue(
                ex.errors().stream().anyMatch(e -> e.contains("currency")),
                () -> "expected currency error, got: " + ex.errors());
    }

    @Test
    void duplicateDepartureDateFails() {
        SnapshotValidationException ex = assertThrows(
                SnapshotValidationException.class,
                () -> SnapshotValidator.validate(fixture("snapshot-v1-invalid-duplicate-dates.json")));
        assertTrue(
                ex.errors().stream().anyMatch(e -> e.contains("Duplicate departure_date")),
                () -> "expected duplicate date error, got: " + ex.errors());
    }

    @Test
    void negativePriceFails() {
        SnapshotValidationException ex = assertThrows(
                SnapshotValidationException.class,
                () -> SnapshotValidator.validate(fixture("snapshot-v1-invalid-negative-price.json")));
        assertTrue(
                ex.errors().stream().anyMatch(e -> e.contains("non-negative")),
                () -> "expected non-negative price error, got: " + ex.errors());
    }

    private static InputStream fixture(String name) {
        InputStream stream = SnapshotValidatorTest.class.getResourceAsStream("/fixtures/" + name);
        if (stream == null) {
            throw new IllegalStateException("Missing test fixture on classpath: /fixtures/" + name);
        }
        return stream;
    }
}
