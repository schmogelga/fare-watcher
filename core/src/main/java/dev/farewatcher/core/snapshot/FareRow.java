package dev.farewatcher.core.snapshot;

import java.util.Objects;
import java.util.Optional;

/**
 * One fare observation for a calendar departure date.
 */
public final class FareRow {

    private final String departureDate;
    private final double price;
    private final String currency;

    public FareRow(String departureDate, double price) {
        this(departureDate, price, null);
    }

    public FareRow(String departureDate, double price, String currency) {
        this.departureDate = Objects.requireNonNull(departureDate, "departureDate");
        this.price = price;
        this.currency = currency;
    }

    public String departureDate() {
        return departureDate;
    }

    public double price() {
        return price;
    }

    public Optional<String> currency() {
        return Optional.ofNullable(currency);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FareRow other)) {
            return false;
        }
        return Double.compare(other.price, price) == 0
                && departureDate.equals(other.departureDate)
                && Objects.equals(currency, other.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(departureDate, price, currency);
    }

    @Override
    public String toString() {
        return "FareRow{departureDate='" + departureDate + "', price=" + price
                + ", currency=" + currency + '}';
    }
}
