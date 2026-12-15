package dev.farewatcher.core.aggregate;

import java.util.Objects;

/**
 * Best buy moment for one selected departure: UTC calendar day of the global minimum price.
 *
 * @see FareAggregator#bestBuyMoment
 */
public final class BestBuyMoment {

    private final String departureDate;
    private final String calendarDay;
    private final double minPrice;
    private final String currency;

    public BestBuyMoment(String departureDate, String calendarDay, double minPrice, String currency) {
        this.departureDate = Objects.requireNonNull(departureDate, "departureDate");
        this.calendarDay = Objects.requireNonNull(calendarDay, "calendarDay");
        this.minPrice = minPrice;
        this.currency = Objects.requireNonNull(currency, "currency");
    }

    public String departureDate() {
        return departureDate;
    }

    /**
     * UTC calendar day when the global min for this departure was observed.
     * If several days share that min, the earliest calendar day wins.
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
        if (!(o instanceof BestBuyMoment other)) {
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
        return "BestBuyMoment{departureDate='" + departureDate + "', calendarDay='" + calendarDay
                + "', minPrice=" + minPrice + ", currency='" + currency + "'}";
    }
}
