# Fare Watcher — Dashboard

Vite + React + TypeScript UI with three tabs:

- **Results** — catalog route, inclusive departure window, **Load history**, Recharts lines, cheapest departure / best-buy highlights, empty and API error states.
- **Control** — independent catalog route and window, then **Collect fares** (`POST /v1/collect`). After a successful collect, open Results, select that route and window, and load history.
- **Registros** — stored fare collections from Core, optional catalog route filter, **Open** for one collection’s rows, and confirmed clears for one collection, one route, or all fare prices.

## Prerequisites

- Node.js 20+
- Core HTTP API on `127.0.0.1:8080`, started with collect paths so Control can run the fixture scraper. From the repo root:

```bash
cd scraper && npm install
cd ../core
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml --node node --scraper ../scraper/bin/cli.js --incoming ../data/snapshots/incoming --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Full local path: [`../README.md`](../README.md#local-fixture-collect-dashboard).

## Scripts

```bash
npm install
npm run dev          # http://localhost:5173 — proxies /api → Core
npm run build
npm run test         # Vitest unit tests
npm run test:e2e     # Playwright (mocked Core API)
npm run test:all
```

## Local fixture collect

1. Start Core and `npm run dev` as above.
2. Open http://localhost:5173 → **Control**.
3. Keep or choose catalog airports (defaults `POA` → `LIS`) and an inclusive window that covers fixture dates `2027-09-10` and `2027-09-17` (defaults `2027-09-10` → `2027-09-17`).
4. Click **Collect fares**. Wait for **Collection finished**.
5. Open **Results**, select the same route and window, click **Load history**.
6. Open **Registros**. The list shows the collection just imported. Click **Open** to see that collection’s departure dates, prices, and currencies.
7. Click **Clear this collection**, **Clear this route**, or **Clear all fare prices**. Read the confirm, which names the slice. **Cancel** leaves the list unchanged. **Confirm** deletes the slice in Core and reloads the list. **Clear this route** stays disabled until this tab’s filter has origin and destination.

Clearing stored prices does not delete airports. Snapshot files under `data/snapshots/` stay where they are.

Collect stays disabled for unknown airports, an inverted range, or while a collect is running. Fixture prices are route-agnostic until live scrape exists.

## Calling Core

- Default: browser requests go to `/api/...`; Vite rewrites to `http://127.0.0.1:8080/...`.
- Override proxy target: `FARE_WATCHER_API_PROXY=http://127.0.0.1:8080 npm run dev`
- Call Core directly (no proxy): set `VITE_API_BASE_URL=http://127.0.0.1:8080` when building or running Vite.

Endpoints used by the UI (see [`../docs/openapi-v0.yaml`](../docs/openapi-v0.yaml)):

- `GET /v1/airports`
- `POST /v1/collect`
- `GET /v1/fares/departures?origin=&destination=`
- `GET /v1/fares/history?origin=&destination=&departure_date=`
- `GET /v1/collections` and `GET /v1/collections?origin=&destination=`
- `GET /v1/collections/rows?source=&origin=&destination=&trip_type=&collected_at=`
- `DELETE /v1/collections?source=&origin=&destination=&trip_type=&collected_at=`
- `DELETE /v1/fares?origin=&destination=` and `DELETE /v1/fares`
