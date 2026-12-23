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
| `data/logs/` | Live scraper step log (`scraper.log`) |

License: [MIT](./LICENSE).

## Prerequisites

- **Core:** JDK 21+, uses the Gradle Wrapper (`./gradlew`)
- **Dashboard / scraper:** Node.js 20+ and npm
- **Live collect:** scraper packages plus Playwright Chromium (see [Install scraper packages and Playwright browsers](#install-scraper-packages-and-playwright-browsers))

## Install scraper packages and Playwright browsers

Collect fails with HTTP 503 if `node` or `scraper/bin/cli.js` is missing, or if scraper dependencies were never installed. Live collect also needs a Chromium build from Playwright.

```bash
cd scraper && npm install
npx playwright install chromium
cd ../dashboard && npm install
```

On Linux, if Chromium fails to start because system libraries are missing, install the Playwright OS packages as well:

```bash
cd scraper
npx playwright install --with-deps chromium
```

Fixture tests (`cd scraper && npm test`) and the `--fixture` CLI path do not launch a browser. Automated tests stay offline and do not hit the live site.

## Local live collect (dashboard)

Core `serve` starts the scraper CLI with origin, destination, the inclusive date window, and `--out-dir`. Omitting `--fixture` selects the live Google Flights date-calendar path. Dashboard **Collect fares** uses that default.

Live fares come from `https://www.google.com/travel/flights`. For a chosen origin, destination, and one-way departure window, the collector reads the per-day prices on the date calendar. Search requires origin and destination. Dates in the window with no calendar price are omitted. The snapshot records the currency the page shows. Schema v1 is unchanged.

Search is anonymous. The repo stores no account credentials, cookies, or card data. There is no paid fare API. A live collect can fail if the site does not show calendar prices; the CLI then exits non-zero and does not write a success snapshot. That failure records the calendar dialog text the scraper read so it appears in the Collect log.

A live collect writes one short step line at a time to the terminal and to `data/logs/scraper.log`: the Collect attempt number, the calendar-price wait used, opened the page, selected one-way, filled origin and destination, opened the calendar, moved to the start date, and whether prices appeared. Each scraper process replaces that log file with the current attempt. Core keeps every attempt in the saved Collect-run log. Success also logs how many days were kept and the page currency. Failure logs the last completed step and the error text. Lines contain only route, dates, step, and error. Fixture collect stays quieter. If Collect fares fails, Control shows the Core error plus the last scraper log lines.

Install scraper packages and Playwright browsers first. Start Core `serve` from `core/`. Gradle runs the process with that directory as the working directory, so repo paths use `../`. These flags point collect at the scraper CLI and the snapshot folders:

```bash
cd core
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml --node node --scraper ../scraper/bin/cli.js --incoming ../data/snapshots/incoming --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
# API: http://127.0.0.1:8080/health
```

Core waits up to **180 seconds** for each scraper process. A timeout returns HTTP 504. If the scraper fails, including `Date calendar prices did not load`, Core retries that same Collect, up to **3 attempts**. Core waits **20 seconds** before the second attempt and **60 seconds** before the third. Attempt 1 keeps the current scraper calendar-price wait of **20 seconds**. Attempt 2 waits **40 seconds** for prices to appear, and attempt 3 waits **60 seconds**. A successful snapshot import ends the retries. If every attempt fails, the Collect run stays a failure, with the last error and the full log.

In a second terminal, start the dashboard (Vite proxies `/api` to Core on `127.0.0.1:8080`):

```bash
cd dashboard
npm run dev
# UI: http://localhost:5173
```

Then in the browser:

1. Open **Control**. Origin and destination default to `POA` and `LIS` (catalog airports). Choose an inclusive one-way departure window, for example `2027-09-10` → `2027-09-12`.
2. Click **Collect fares**. The button shows **Collecting…** while Core runs the scraper, including retries, then **Collection finished** with the number of imported rows, or an error if every attempt failed. On failure, Control shows the Core error and the last lines from `data/logs/scraper.log`.
   To import JSON snapshots already sitting in `data/snapshots/incoming/`, click **Import incoming snapshots**. Core imports every JSON file in that folder on the `serve` connection: valid files move to `processed/`, invalid files move to `quarantine/`, and re-import stays idempotent. Control then shows how many files imported, how many rows were inserted, and how many files were quarantined. An empty incoming folder is a success with zero files.
   To track that Control route, click **Register for tracking**. The same origin–destination pair may be registered again with a different window. **Collect now** on a registered route Collects that tracking’s saved window immediately. Select a registered route to open **Collect times** or **Collect runs**; both start collapsed. Expanded Collect runs list manual Collect fares, **Collect now**, scheduled Collects, and failures. **Show log** opens that run’s saved scraper log. Incoming-folder imports stay out of this list. **Delete tracking** removes only that registration after confirmation and stops future scheduled Collect for it. Collected fares and Results history stay. Control then stops showing that tracking’s Collect runs and logs. Stored fare collections stay on **Registros**.
   Expand **Collect times** on a selected tracking to add, edit, or remove that route’s `HH:mm` times. A new tracking starts with **10:00** and **16:00 America/Sao_Paulo**. **Add time** registers another `HH:mm` time on that tracking. **Save** edits an existing time. **Remove** drops one time and keeps at least one. A duplicate time on the same tracking is rejected. The dashboard prints dates as `dd/mm/aaaa` and timestamps as `dd/mm/aaaa HH:mm` in America/Sao_Paulo. Results and Control Start and End are date selectors. Core still stores and returns ISO dates and timestamps.
3. Open **Results**. Select the same route and window if they are not already set (the tabs keep independent state). Click **Load history**. The chart, cheapest-departure highlight, and paginable departure-date calendar use stored departure dates inside that window.
4. Open **Registros**. The tab lists every stored collection, newest `collected_at` first, with route, source, price count, and departure dates. The route filter on this tab is independent of Results and Control.
5. Click **Open** on one collection. The rows for that collection appear with departure date, price, and currency. **Close**, or open another collection, to switch the rows.
6. To remove stored prices, use **Clear this collection**, **Clear this route**, or **Clear all fare prices**. Each action opens an in-page confirm that names the slice. **Cancel** leaves Core unchanged. **Confirm** deletes that slice and reloads the list. **Clear this route** stays disabled until the Registros filter has both origin and destination. After a successful clear, Results reloads when the deleted route is the one currently shown on the chart; if that route has no remaining prices, Results shows the empty history state.

Clearing removes `fare_points` rows only. The airport catalog stays, so Results and Control can still choose airports. Snapshot files in `data/snapshots/incoming/`, `processed/`, and `quarantine/` stay in place. A later `import` of a processed snapshot can insert those prices again.

Collect stays disabled until both airports are in the catalog and the start date is on or before the end date.

A manual live collect for one route and window, without the dashboard:

```bash
cd scraper
node bin/cli.js \
  --origin POA --destination LIS \
  --from-date 2027-09-10 --to-date 2027-09-12
```

On success the CLI prints `Wrote snapshot (N fares): <path>`. If `serve` is running, import every JSON file in the incoming folder from Control with **Import incoming snapshots**, or with `POST /v1/import`. To import one file with the CLI, stop `serve` first if it already has the same `--db` open:

```bash
cd core
./gradlew run --args='import ../data/snapshots/incoming/<snapshot-file>.json --db ../data/fare-watcher.db --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Then start `serve` and the dashboard, and load **Results** for the same route and window. **Collect fares** already imports the snapshot on the `serve` connection.

`serve` keeps the SQLite file open. Stop it before running a separate CLI `import` against the same `--db`. Dashboard **Import incoming snapshots** and `POST /v1/import` use the connection `serve` already holds.

## Tracked routes

Keep Core `serve` running if you want scheduled Collect. Each tracked route has its own Collect times. A new tracking starts with **10:00** and **16:00 America/Sao_Paulo**. Existing trackings keep the times previously saved on the shared list; if that list was never saved, those trackings use **10:00** and **16:00**. While `serve` is up, Core Collects a tracked route only at that route’s saved times. Routes that share a time still run one after another in registration order. Each scheduled Collect uses that route’s stored origin, destination, and departure window. The stored window stays on those calendar dates. Select a tracking on Control and expand **Collect times** to add, edit, or remove that route’s `HH:mm` times; at least one time stays, and a duplicate on the same tracking is rejected. **Collect now** Collects that tracking immediately.

Scheduled Collect uses the same path as **Collect fares**: Core starts the scraper CLI without `--fixture`, the CLI writes a snapshot, and Core imports it on the `serve` connection. Manual Collect and scheduled Collect both retry through Core. One route’s retries finish before the next tracked route in the same slot starts. Live search stays anonymous, with no credentials and no paid API. Automated tests stay on stub or fixture scrapers and do not hit the live site. Snapshot schema v1 is unchanged.

A slot that passes while `serve` is down is skipped. Core does not Collect that missed slot later. Manual Collect fares, **Collect now**, and scheduled Collects appear on the selected route’s list, with the saved scraper log for success and failure. Core keeps every Collect run. Deleting a tracking removes only that registration; imported fares stay, and Control shows Collect runs only for trackings that are still registered.

The M6.5 cron example in [`scraper/README.md`](./scraper/README.md) is a separate CLI dry-run. Do not use `scripts/scrape-and-import.sh` as the tracking runner while `serve` holds SQLite.

Package details: [`core/README.md`](./core/README.md), [`dashboard/README.md`](./dashboard/README.md), [`scraper/README.md`](./scraper/README.md).

## Local fixture path (offline)

Pass `--fixture` to keep the offline HTML path. Fixture prices do not depend on the route: any catalog pair in a window that covers the fixture dates imports the same sample fares (`2027-09-10` and `2027-09-17` in `scraper/fixtures/sample-results.html`).

```bash
cd scraper
npm install
npm test
node bin/cli.js --help
node bin/cli.js \
  --origin POA --destination LIS \
  --from-date 2027-09-10 --to-date 2027-09-17 \
  --fixture fixtures/sample-results.html
```

Import the snapshot the CLI printed, then start `serve` and the dashboard as in [Local live collect](#local-live-collect-dashboard). Open **Results**, select `POA` → `LIS` and `2027-09-10` → `2027-09-17`, and click **Load history**. Open **Registros** to list the collection.

Dashboard **Collect fares** starts the live CLI. For an offline dashboard collect, point `--node` and `--scraper` at a wrapper that adds `--fixture`. The Core tests use [`core/src/test/resources/collect/fixture-cli-scraper.sh`](./core/src/test/resources/collect/fixture-cli-scraper.sh) with `--node /bin/bash` for that purpose:

```bash
cd core
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml --node /bin/bash --scraper ../core/src/test/resources/collect/fixture-cli-scraper.sh --incoming ../data/snapshots/incoming --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

With that wrapper, **Collect fares** stays on the fixture path. The default `POA` → `LIS` window `2027-09-10` → `2027-09-17` covers the fixture dates.

Scheduler examples can keep a fixture dry-run or call the live CLI; both are documented in [`scraper/README.md`](./scraper/README.md).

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

Start the localhost Core HTTP API with the collect paths in [Local live collect](#local-live-collect-dashboard). A shorter `serve` still binds `127.0.0.1:8080` (OpenAPI at [`docs/openapi-v0.yaml`](./docs/openapi-v0.yaml)):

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
# POST http://127.0.0.1:8080/v1/import
# GET|POST http://127.0.0.1:8080/v1/tracked-routes
# DELETE http://127.0.0.1:8080/v1/tracked-routes?id=1
# GET http://127.0.0.1:8080/v1/collect-runs?tracked_route_id=1
# GET http://127.0.0.1:8080/v1/collect-runs?origin=POA&destination=LIS&from_date=2027-09-10&to_date=2027-09-17
# GET http://127.0.0.1:8080/v1/collect-runs
# GET http://127.0.0.1:8080/v1/collect-times?tracked_route_id=1
# POST|PATCH http://127.0.0.1:8080/v1/collect-times
# DELETE http://127.0.0.1:8080/v1/collect-times?tracked_route_id=1&time=16:00
# GET http://127.0.0.1:8080/openapi.yaml
```

Collect defaults resolve `../scraper/bin/cli.js` and `../data/snapshots/...` when the process starts from `core/`. Pass the flags above when you want those paths explicit. Override bind only intentionally, e.g. `--host 0.0.0.0` (not recommended without auth). Core waits up to **180 seconds** for each scraper process. A failed Collect is retried up to **3 attempts**, with **20 seconds** before the second attempt and **60 seconds** before the third.

Snapshot contract (M1): see [`docs/snapshot-schema-v1.md`](./docs/snapshot-schema-v1.md). Fixtures live under `docs/fixtures/`; core rejects invalid payloads and duplicate `departure_date` rows. Scrapers should emit one (min) price per date via `FareProducerRules`. Persistence (M2): raw `fare_points` in SQLite with a unique key on `(source, origin, destination, trip_type, collected_at, departure_date)`. Aggregation (M3): `FareAggregator` — min-per-UTC-calendar-day series, cheapest departure (latest-day min), best buy moment (calendar day of global min for a selected departure); see [`docs/aggregation-rules-v0.md`](./docs/aggregation-rules-v0.md). HTTP API (M4): JDK `HttpServer` on loopback — health, airport catalog, stored departure dates, fare history series + insights, collect, incoming snapshot import, tracked routes, Collect runs with saved scraper logs, per-tracking Collect times, stored collections and their rows, fare-price deletes, checked-in OpenAPI. While `serve` is running, Core also Collects each registered route at that route’s saved Collect times. A new tracking starts with 10:00 and 16:00 America/Sao_Paulo.

### Dashboard (`dashboard/`)

Three tabs: **Results** (route + inclusive departure window, Recharts history, cheapest-departure highlight, paginable departure-date calendar, empty and API error states), **Control** (same selectors, then **Collect fares**, **Import incoming snapshots**, **Register for tracking**, the tracked-route list, Collect times for the selected tracking, **Delete tracking**, and Collect-run logs), and **Registros** (list stored collections, open one collection’s rows, and clear a collection, a route, or all fare prices after confirmation). Calls Core via Vite `/api` proxy (or `VITE_API_BASE_URL`).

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

Pass `--fixture` for the offline HTML path (no network, no browser). Omitting `--fixture` reads per-day prices from the Google Flights date calendar and writes a schema v1 snapshot under `data/snapshots/incoming/`. Core `POST /v1/collect` runs this CLI without `--fixture`. Automated tests stay on fixtures and stubbed live samples. Cron/systemd examples: [`scraper/README.md`](./scraper/README.md).

```bash
cd scraper
npm install
npx playwright install chromium   # live collect and Collect fares
npm test                          # offline; no browser
node bin/cli.js --help
node bin/cli.js \
  --origin POA --destination LIS \
  --from-date 2027-09-01 --to-date 2027-10-31 \
  --fixture fixtures/sample-results.html
```

## Data directories

Snapshot folders (tracked via `.gitkeep`) and SQLite DB:

- `data/snapshots/incoming/` — scraper / manual drop for import
- `data/snapshots/processed/` — after successful import
- `data/snapshots/quarantine/` — invalid payloads (no DB insert)
- `data/logs/scraper.log` — live collect step lines (gitignored)
- `data/fare-watcher.db` — SQLite (created on first import or `serve`; gitignored)

Do not commit real SQLite DBs or live scrape outputs; local artifacts under `data/` are gitignored. Checked-in golden fixtures under `docs/fixtures/` are intentional.
