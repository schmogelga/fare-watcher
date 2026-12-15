package dev.farewatcher.core.aggregate;

import java.util.Objects;

/**
 * Cheapest selected departure using each departure's latest calendar-day minimum price.
 *
 * @see FareAggregator#cheapestDeparture
 */
public final class CheapestDeparture {

    private final String departureDate;
    private final double price;
    private final String currency;
    private final String asOfCalendarDay;

    public CheapestDeparture(String departureDate, double price, String currency, String asOfCalendarDay) {
        this.departureDate = Objects.requireNonNull(departureDate, "departureDate");
        this.price = price;
        this.currency = Objects.requireNonNull(currency, "currency");
        this.asOfCalendarDay = Objects.requireNonNull(asOfCalendarDay, "asOfCalendarDay");
    }

    public String departureDate() {
        return departureDate;
    }

    /** Latest-day min price for this departure. */
    public double price() {
        return price;
    }

    public String currency() {
        return currency;
    }

    /** UTC calendar day of the latest collection day used for {@link #price()}. */
    public String asOfCalendarDay() {
        return asOfCalendarDay;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CheapestDeparture other)) {
            return false;
        }
        return Double.compare(other.price, price) == 0
                && departureDate.equals(other.departureDate)
                && currency.equals(other.currency)
                && asOfCalendarDay.equals(other.asOfCalendarDay);
    }

    @Override
    public int hashCode() {
        return Objects.hash(departureDate, price, currency, asOfCalendarDay);
    }

    @Override
    public String toString() {
        return "CheapestDeparture{departureDate='" + departureDate + "', price=" + price
                + ", currency='" + currency + "', asOfCalendarDay='" + asOfCalendarDay + "'}";
    }
}
