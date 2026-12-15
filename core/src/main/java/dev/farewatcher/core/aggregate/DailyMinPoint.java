package dev.farewatcher.core.aggregate;

import java.util.Objects;

/**
 * One chart series point: minimum price observed on a UTC calendar day for a departure date.
 */
public final class DailyMinPoint {

    private final String departureDate;
    private final String calendarDay;
    private final double minPrice;
    private final String currency;

    public DailyMinPoint(String departureDate, String calendarDay, double minPrice, String currency) {
        this.departureDate = Objects.requireNonNull(departureDate, "departureDate");
        this.calendarDay = Objects.requireNonNull(calendarDay, "calendarDay");
        this.minPrice = minPrice;
        this.currency = Objects.requireNonNull(currency, "currency");
    }

    /** Travel departure date {@code YYYY-MM-DD}. */
    public String departureDate() {
        return departureDate;
    }

    /**
     * UTC calendar day of collection ({@code YYYY-MM-DD}), derived from {@code collected_at}.
     */
    public String calendarDay() {
        return calendarDay;
    }

    public double minPrice() {
        return minPrice;
    }

    public String currency() {
        return currency;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DailyMinPoint other)) {
            return false;
        }
        return Double.compare(other.minPrice, minPrice) == 0
                && departureDate.equals(other.departureDate)
                && calendarDay.equals(other.calendarDay)
                && currency.equals(other.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(departureDate, calendarDay, minPrice, currency);
    }

    @Override
    public String toString() {
        return "DailyMinPoint{departureDate='" + departureDate + "', calendarDay='" + calendarDay
                + "', minPrice=" + minPrice + ", currency='" + currency + "'}";
    }
}
