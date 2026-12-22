package dev.farewatcher.core.db;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shared Collect clock times in America/Sao_Paulo. Times are {@code HH:mm}. When none have
 * been saved yet, the defaults are 10:00 and 16:00.
 */
public final class CollectTimes {

    public static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    public static final String DEFAULT_MORNING = "10:00";
    public static final String DEFAULT_AFTERNOON = "16:00";
    public static final List<String> DEFAULTS = List.of(DEFAULT_MORNING, DEFAULT_AFTERNOON);

    private static final Pattern HH_MM = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private CollectTimes() {}

    /** Returns a normalized {@code HH:mm} value, or {@code null} when the input is invalid. */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (!HH_MM.matcher(trimmed).matches()) {
            return null;
        }
        return trimmed;
    }

    public static LocalTime parse(String hhmm) {
        String normalized = normalize(hhmm);
        if (normalized == null) {
            throw new IllegalArgumentException("time must be HH:mm");
        }
        try {
            return LocalTime.parse(normalized, FORMAT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("time must be HH:mm", e);
        }
    }

    public static String format(LocalTime time) {
        return time.format(FORMAT);
    }
}
