# fare-watcher

Personal flight fare tracker with a modular core and pluggable connectors.

Monorepo layout:

| Path | Role |
| --- | --- |
| `core/` | Java + Gradle domain/API host (validator, ingest, aggregations, localhost HTTP) |
| `dashboard/` | Vite + React + TypeScript UI |
| `scraper/` | Node + Playwright collector CLI |
| `docs/` | Snapshot schema v1 + golden/invalid fixtures |
| `data/snapshots/` | Snapshot file store (`incoming/`, `processed/`, `quarantine/`) |

License: [MIT](./LICENSE).

## Prerequisites

- **Core:** JDK 21+, uses the Gradle Wrapper (`./gradlew`)
- **Dashboard / scraper:** Node.js 20+ and npm

## Local fixture collect (dashboard)

This is the fixture path only. Core starts the scraper against the local HTML fixture, imports the snapshot, and the dashboard charts the stored history. Live HTTPS scrape is not enabled.

Install Node packages first. Collect fails with HTTP 503 if `node` or `scraper/bin/cli.js` is missing, or if scraper dependencies were never installed.

```bash
cd scraper && npm install
cd ../dashboard && npm install
```

Start Core `serve` from `core/`. Gradle runs the process with that directory as the working directory, so repo paths use `../`. These flags point collect at the fixture scraper and the snapshot folders:

```bash
cd core
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml --node node --scraper ../scraper/bin/cli.js --incoming ../data/snapshots/incoming --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
# API: http://127.0.0.1:8080/health
```

In a second terminal, start the dashboard (Vite proxies `/api` to Core on `127.0.0.1:8080`):

```bash
cd dashboard
npm run dev
# UI: http://localhost:5173
```

Then in the browser:

1. Open **Control**. Origin and destination default to `POA` and `LIS` (catalog airports). The default departure window is `2027-09-10` → `2027-09-17`, which includes fixture dates `2027-09-10` and `2027-09-17`.
2. Click **Collect fares**. The button shows **Collecting…**, then **Collection finished** with the number of imported rows.
3. Open **Results**. Select the same route and window if they are not already set (the tabs keep independent state). Click **Load history**. The chart and highlights use stored departure dates inside that window.
4. Open **Registros**. The tab lists every stored collection, newest `collected_at` first, with route, source, price count, and departure dates. The route filter on this tab is independent of Results and Control.
5. Click **Open** on one collection. The rows for that collection appear with departure date, price, and currency. **Close**, or open another collection, to switch the rows.
6. To remove stored prices, use **Clear this collection**, **Clear this route**, or **Clear all fare prices**. Each action opens an in-page confirm that names the slice. **Cancel** leaves Core unchanged. **Confirm** deletes that slice and reloads the list. **Clear this route** stays disabled until the Registros filter has both origin and destination. After a successful clear, Results reloads when the deleted route is the one currently shown on the chart; if that route has no remaining prices, Results shows the empty history state.

Clearing removes `fare_points` rows only. The airport catalog stays, so Results and Control can still choose airports. Snapshot files in `data/snapshots/incoming/`, `processed/`, and `quarantine/` stay in place. A later `import` of a processed snapshot can insert those prices again.

Collect stays disabled until both airports are in the catalog and the start date is on or before the end date. The fixture prices do not depend on the route: any catalog pair in that window imports the same sample fares.

`serve` keeps the SQLite file open. Stop it before running a separate `import` against the same `--db`.

Package details: [`core/README.md`](./core/README.md), [`dashboard/README.md`](./dashboard/README.md), [`scraper/README.md`](./scraper/README.md).

## Build & run (per package)

### Core (`core/`)

```bash
cd core
./gradlew test  # schema validator + ingest + aggregation + HTTP API tests
./gradlew build
./gradlew run   # prints version banner
```

From `core/`, import one snapshot into SQLite (valid → `processed/`, invalid → `quarantine/`, re-import is idempotent):

```bash
cd core
./gradlew run --args='import ../docs/fixtures/snapshot-v1-valid.json --db ../data/fare-watcher.db --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Start the localhost Core HTTP API with the collect paths in [Local fixture collect](#local-fixture-collect-dashboard). A shorter `serve` still binds `127.0.0.1:8080` (OpenAPI at [`docs/openapi-v0.yaml`](./docs/openapi-v0.yaml)):

```bash
cd core
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml'
# GET http://127.0.0.1:8080/health
# GET http://127.0.0.1:8080/v1/airports
# GET http://127.0.0.1:8080/v1/fares/departures?origin=POA&destination=LIS
# GET http://127.0.0.1:8080/v1/fares/history?origin=POA&destination=LIS&departure_date=2027-09-10
# GET http://127.0.0.1:8080/v1/collections
# GET http://127.0.0.1:8080/v1/collections/rows?source=playwright-generic&origin=POA&destination=LIS&trip_type=one_way&collected_at=2026-12-15T14:30:00Z
# DELETE http://127.0.0.1:8080/v1/collections?source=playwright-generic&origin=POA&destination=LIS&trip_type=one_way&collected_at=2026-12-15T14:30:00Z
# DELETE http://127.0.0.1:8080/v1/fares?origin=POA&destination=LIS
# DELETE http://127.0.0.1:8080/v1/fares
# POST http://127.0.0.1:8080/v1/collect
# GET http://127.0.0.1:8080/openapi.yaml
```

Collect defaults resolve `../scraper/bin/cli.js` and `../data/snapshots/...` when the process starts from `core/`. Pass the flags above when you want those paths explicit. Override bind only intentionally, e.g. `--host 0.0.0.0` (not recommended without auth).

Snapshot contract (M1): see [`docs/snapshot-schema-v1.md`](./docs/snapshot-schema-v1.md). Fixtures live under `docs/fixtures/`; core rejects invalid payloads and duplicate `departure_date` rows. Scrapers should emit one (min) price per date via `FareProducerRules`. Persistence (M2): raw `fare_points` in SQLite with a unique key on `(source, origin, destination, trip_type, collected_at, departure_date)`. Aggregation (M3): `FareAggregator` — min-per-UTC-calendar-day series, cheapest departure (latest-day min), best buy moment (calendar day of global min for a selected departure); see [`docs/aggregation-rules-v0.md`](./docs/aggregation-rules-v0.md). HTTP API (M4): JDK `HttpServer` on loopback — health, airport catalog, stored departure dates, fare history series + insights, fixture collect, stored collections and their rows, fare-price deletes, checked-in OpenAPI.

### Dashboard (`dashboard/`)

Three tabs: **Results** (route + inclusive departure window, Recharts history, cheapest departure / best-buy highlights, empty and API error states), **Control** (same selectors, then **Collect fares**), and **Registros** (list stored collections, open one collection’s rows, and clear a collection, a route, or all fare prices after confirmation). Calls Core via Vite `/api` proxy (or `VITE_API_BASE_URL`).

```bash
cd dashboard
npm install
npm run build
npm run test         # Vitest
npm run test:e2e     # Playwright with mocked Core API
npm run dev          # http://localhost:5173 — proxies /api → http://127.0.0.1:8080
```

Details: [`dashboard/README.md`](./dashboard/README.md).

### Scraper (`scraper/`)

Offline HTML fixture → schema v1 snapshot under `data/snapshots/incoming/` (M6.1–M6.3). Core `POST /v1/collect` runs this CLI. No live network scrape (`M6.4` deferred). Cron/systemd examples: [`scraper/README.md`](./scraper/README.md).

```bash
cd scraper
npm install
npm test
node bin/cli.js --help
node bin/cli.js \
  --origin POA --destination LIS \
  --from-date 2027-09-01 --to-date 2027-10-31
```

Playwright remains a declared dependency for a future live connector; the fixture path does not launch a browser.

## Data directories

Snapshot folders (tracked via `.gitkeep`) and SQLite DB:

- `data/snapshots/incoming/` — scraper / manual drop for import
- `data/snapshots/processed/` — after successful import
- `data/snapshots/quarantine/` — invalid payloads (no DB insert)
- `data/fare-watcher.db` — SQLite (created on first import or `serve`; gitignored)

Do not commit real SQLite DBs or live scrape outputs; local artifacts under `data/` are gitignored. Checked-in golden fixtures under `docs/fixtures/` are intentional.
