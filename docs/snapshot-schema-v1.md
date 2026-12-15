# Snapshot schema v1

Canonical file the scraper writes and the core imports.

## Format

- Encoding: UTF-8
- Media: single JSON object (preferred) or JSONL of fare rows with a sidecar header — **v1 uses one JSON object**
- File name suggestion: `{source}_{origin}-{destination}_{collected_at}.json` (not enforced)

## Root object

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `schema_version` | string | yes | Literal `"1"` |
| `collected_at` | string | yes | ISO-8601 instant (UTC preferred), e.g. `2026-12-15T14:30:00Z` |
| `origin` | string | yes | IATA or agreed code, uppercase, e.g. `POA` |
| `destination` | string | yes | Same as origin |
| `trip_type` | string | yes | Literal `"one_way"` in v1 |
| `source` | string | yes | Connector id, e.g. `playwright-generic` |
| `currency` | string | yes | ISO 4217 default for rows, e.g. `BRL` |
| `fares` | array | yes | Zero or more fare rows; empty allowed but useless |

## Fare row

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `departure_date` | string | yes | Calendar date `YYYY-MM-DD` (local travel date, not timezone-shifted) |
| `price` | number | yes | Non-negative; major units (e.g. reais), not cents |
| `currency` | string | no | Defaults to root `currency` if omitted |

Optional later (not in v1 required set): `airline`, `stops`, `deep_link`.

## Normalization rules (producer)

1. At most **one row per `departure_date`** in `fares`. If the scrape sees several flights, emit the **minimum price** for that date.
2. Do not include cookies, HTML, or secrets.
3. `origin` / `destination` / `source` are snapshot-scoped (same for all rows).

Core exposes `FareProducerRules.onePricePerDepartureDate` for scrapers that need this collapse before writing a snapshot.

## Consumer rules (core)

1. Reject if `schema_version` ≠ `"1"` or required fields missing/wrong type.
2. Reject negative `price` or malformed dates.
3. On duplicate `departure_date` in file: reject **or** take min — **v1: reject** (scraper must normalize).
4. Persist raw points keyed so re-import of the same logical snapshot is idempotent (implementation detail in ingest).

## Example (valid)

```json
{
  "schema_version": "1",
  "collected_at": "2026-12-15T14:30:00Z",
  "origin": "POA",
  "destination": "LIS",
  "trip_type": "one_way",
  "source": "playwright-generic",
  "currency": "BRL",
  "fares": [
    { "departure_date": "2027-09-10", "price": 2890.5 },
    { "departure_date": "2027-09-17", "price": 3120.0 },
    { "departure_date": "2027-10-01", "price": 2750.0 }
  ]
}
```

## Example (invalid — missing field)

```json
{
  "schema_version": "1",
  "collected_at": "2026-12-15T14:30:00Z",
  "origin": "POA",
  "destination": "LIS",
  "trip_type": "one_way",
  "source": "playwright-generic",
  "fares": [{ "departure_date": "2027-09-10", "price": 2890.5 }]
}
```

(missing root `currency`)

## Fixtures

- [valid](./fixtures/snapshot-v1-valid.json)
- [invalid — missing currency](./fixtures/snapshot-v1-invalid-missing-currency.json)
- [invalid — duplicate departure_date](./fixtures/snapshot-v1-invalid-duplicate-dates.json)
- [invalid — negative price](./fixtures/snapshot-v1-invalid-negative-price.json)

## Checklist mapping

Closes **M1.1**; fixtures and `core` validator support **M1.2–M1.4**.
