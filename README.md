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

## Build & run (per package)

### Core (`core/`)

```bash
cd core
./gradlew test  # schema validator + ingest + aggregation + HTTP API tests
./gradlew build
./gradlew run   # prints version banner
```

From the **repo root**, import one snapshot into SQLite (valid → `processed/`, invalid → `quarantine/`, re-import is idempotent):

```bash
cd core
./gradlew run --args='import ../docs/fixtures/snapshot-v1-valid.json --db ../data/fare-watcher.db --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Start the localhost Core HTTP API (binds `127.0.0.1` by default; OpenAPI at [`docs/openapi-v0.yaml`](./docs/openapi-v0.yaml)):

```bash
cd core
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml'
# GET http://127.0.0.1:8080/health
# GET http://127.0.0.1:8080/v1/fares/history?origin=POA&destination=GRU&departure_date=2027-09-10
# GET http://127.0.0.1:8080/openapi.yaml
```

Override bind only intentionally, e.g. `--host 0.0.0.0` (not recommended without auth).

Snapshot contract (M1): see [`docs/snapshot-schema-v1.md`](./docs/snapshot-schema-v1.md). Fixtures live under `docs/fixtures/`; core rejects invalid payloads and duplicate `departure_date` rows. Scrapers should emit one (min) price per date via `FareProducerRules`. Persistence (M2): raw `fare_points` in SQLite with a unique key on `(source, origin, destination, trip_type, collected_at, departure_date)`. Aggregation (M3): `FareAggregator` — min-per-UTC-calendar-day series, cheapest departure (latest-day min), best buy moment (calendar day of global min for a selected departure); see [`docs/aggregation-rules-v0.md`](./docs/aggregation-rules-v0.md). HTTP API (M4): JDK `HttpServer` on loopback — health, fare history series + insights, checked-in OpenAPI.

### Dashboard (`dashboard/`)

MVP M5 UI: route + multi-date selection, Recharts history lines, cheapest departure / best-buy highlights, empty and API error states. Calls Core via Vite `/api` proxy (or `VITE_API_BASE_URL`).

```bash
cd dashboard
npm install
npm run build
npm run test         # Vitest
npm run test:e2e     # Playwright with mocked Core API
npm run dev          # proxies /api → http://127.0.0.1:8080
```

Details: [`dashboard/README.md`](./dashboard/README.md).

### Scraper (`scraper/`)

Offline HTML fixture → schema v1 snapshot under `data/snapshots/incoming/` (M6.1–M6.3). No live network scrape (`M6.4` deferred). Cron/systemd examples: [`scraper/README.md`](./scraper/README.md).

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
- `data/fare-watcher.db` — SQLite (created on first import; gitignored)

Do not commit real SQLite DBs or live scrape outputs; local artifacts under `data/` are gitignored. Checked-in golden fixtures under `docs/fixtures/` are intentional.
