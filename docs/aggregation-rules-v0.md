# Aggregation rules v0 (M3)

Chart roll-up rules for fare history. Implemented in `core` as `FareAggregator` and exposed by `GET /v1/fares/history` (see [`openapi-v0.yaml`](./openapi-v0.yaml)).

Raw observations stay in `fare_points`. Aggregations are query-time.

## Calendar day

UTC date prefix of ISO-8601 `collected_at` (`YYYY-MM-DD`), e.g. `2026-12-15T14:30:00Z` → `2026-12-15`.

## M3.1 — Min price per calendar day (series)

For a route (`origin`, `destination`) and a set of selected `departure_date` values:

- Group by `(departure_date, calendar_day)`.
- Emit `MIN(price)` (and a currency from that group).
- Multiple collections on the same UTC day collapse to one point — the day’s minimum.

Used as the chart series (one line per selected departure).

## M3.2 — Cheapest departure

Among the selected departures, take each departure’s **latest** calendar-day min price, then pick the departure with the **lowest** of those values.

- “Latest” = maximum `calendar_day` that has data for that departure.
- Ties: lexicographically earliest `departure_date`.

This answers “which selected departure looks cheapest *now*” (by last observed day), not “which had the best historical trough.”

## M3.3 — Best buy moment

**Definition chosen:** for **one selected** `departure_date`, the UTC calendar day on which the **global minimum** price for that departure appears.

- Built from the daily-min series for that departure, then the day(s) whose min equals the overall min.
- If several days share the global min, the **earliest** calendar day wins.
- Not computed across the whole multi-date selection (call once per departure of interest).

## Checklist mapping

Closes **M3.1–M3.3**. HTTP exposure of these values is **M4.3–M4.4**.
