# Fare Watcher — Dashboard

Vite + React + TypeScript UI with three tabs:

- **Results** — catalog route, inclusive departure window (starts **01/08/2027** through **31/10/2027**), **Load history**, Recharts lines, cheapest-departure highlight, a paginable departure-date calendar colored from the loaded history, empty and API error states.
- **Control** — independent catalog route and window (same **01/08/2027** through **31/10/2027** default), then **Collect fares** (`POST /v1/collect`). **Import incoming snapshots** (`POST /v1/import`) imports every JSON snapshot currently in the Core incoming folder and shows imported files, inserted rows, and quarantined files. An empty incoming folder is a success with zero files. **Register for tracking** (`POST /v1/tracked-routes`) saves the Control route and window. **Collect now** on a registered route posts that tracking’s saved window to `POST /v1/collect`. Select a tracked route to expand **Collect times** or **Collect runs**; both start collapsed. Expanded Collect runs come from `GET /v1/collect-runs?tracked_route_id=` and **Show log** opens one run’s scraper log. **Delete tracking** (`DELETE /v1/tracked-routes?id=`) removes only that registration after confirmation. Collected fares stay on Registros. Control then stops showing that tracking’s Collect runs. A new tracking starts with **10:00** and **16:00 America/Sao_Paulo**. Expand **Collect times** (`GET /v1/collect-times?tracked_route_id=`) to edit them. **Add time** (`POST /v1/collect-times`) registers another `HH:mm` time on that tracking. **Save** (`PATCH /v1/collect-times`) edits an existing time. **Remove** (`DELETE /v1/collect-times?tracked_route_id=&time=`) drops one time and keeps at least one. A duplicate time on the same tracking is rejected. The dashboard prints dates as `dd/mm/aaaa` and timestamps as `dd/mm/aaaa HH:mm` in America/Sao_Paulo. Results and Control Start and End are date selectors. After a successful collect or import, open Results, select that route and window, and load history.
- **Registros** — stored fare collections from Core, optional catalog route filter, **Open** for one collection’s rows, and confirmed clears for one collection, one route, or all fare prices.

## Prerequisites

- Node.js 20+
- Core HTTP API on `127.0.0.1:8080`, started with collect paths so Control can run the scraper CLI. From the repo root:

```bash
cd scraper && npm install
npx playwright install chromium
cd ../core
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml --node node --scraper ../scraper/bin/cli.js --incoming ../data/snapshots/incoming --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Full local path: [`../README.md`](../README.md#local-live-collect-dashboard). Offline fixture path: [`../README.md`](../README.md#local-fixture-path-offline).

## Scripts

```bash
npm install
npm run dev          # http://localhost:5173 — proxies /api → Core
npm run build
npm run test         # Vitest unit tests
npm run test:e2e     # Playwright (mocked Core API)
npm run test:all
```

## Local collect

1. Start Core and `npm run dev` as above. Install Playwright Chromium in `scraper/` before a live collect.
2. Open http://localhost:5173 → **Control**.
3. Keep or choose catalog airports (defaults `POA` → `LIS`) and an inclusive one-way window. Results and Control start with **01/08/2027** through **31/10/2027**.
4. Click **Collect fares**. Core waits up to **300 seconds** for each scraper process and retries a failed Collect up to **3 attempts**. Wait for **Collection finished**, or read the error if every attempt failed. On failure, Control shows the Core error and the last scraper log lines.
5. To import JSON snapshots already in the Core incoming folder, click **Import incoming snapshots**. Control shows imported files, inserted rows, and quarantined files. An empty folder is a success with zero files.
6. Click **Register for tracking** to save the Control route and window. A new tracking starts with **10:00** and **16:00 America/Sao_Paulo**. **Collect now** Collects that tracking immediately. Select the registered route, then expand **Collect times** or **Collect runs**. Add, edit, or remove that route’s `HH:mm` times; at least one time stays, and a duplicate on the same tracking is rejected. **Show log** opens that run’s scraper log. **Delete tracking** removes only that registration after confirmation and stops future scheduled Collect for it. Collected fares stay on Registros, and Control hides that tracking’s Collect runs. Keep Core `serve` running so each tracking Collects at its saved America/Sao_Paulo times. Displayed dates use `dd/mm/aaaa`.
7. Open **Results**, select the same route and window, click **Load history**. After history loads, Results shows a calendar of the loaded departure months. **Previous** and **Next** move between those months. The calendar paints each loaded day from that series: blue for up to 3 dates that contain the single lowest observed price, green for up to 3 dates with the lowest average prices, and red for up to 3 dates with the highest average prices. A date that qualifies for more than one color is blue first, then green, then red. Ties use the earliest departure date. Unhighlighted dates stay uncolored. Chart lines use those same criteria colors; every other departure date is a light gray (`#d0d0d0`) line. Criteria lines are drawn in front of the gray lines, and leftover gray dots are omitted so they cannot cover those lines. The chart has no date legend. **Show leftover gray lines** hides and shows those leftover lines while the colored criteria lines stay. Core still returns best-buy moments on the history API; the dashboard no longer shows that highlight. The Start and End date selectors stay unrestricted beyond the existing inverted-range check.
8. Open **Registros**. The list shows the collection just imported. Click **Open** to see that collection’s departure dates, prices, and currencies.
9. Click **Clear this collection**, **Clear this route**, or **Clear all fare prices**. Read the confirm, which names the slice. **Cancel** leaves the list unchanged. **Confirm** deletes the slice in Core and reloads the list. **Clear this route** stays disabled until this tab’s filter has origin and destination.

Clearing stored prices does not delete airports. Snapshot files under `data/snapshots/` stay where they are.

Default **Collect fares** uses the live Google Flights date-calendar path. For offline history, write a fixture snapshot with `scraper` `--fixture`, import it with Core, then load **Results**. Offline dashboard collect is documented in [`../README.md`](../README.md#local-fixture-path-offline).

Collect stays disabled for unknown airports, an inverted range, or while a collect or incoming import is running. **Import incoming snapshots** stays available when the collect route is unknown. Live fares come from the date calendar for the selected route. Fixture prices are route-agnostic.

## Calling Core

- Default: browser requests go to `/api/...`; Vite rewrites to `http://127.0.0.1:8080/...`.
- Override proxy target: `FARE_WATCHER_API_PROXY=http://127.0.0.1:8080 npm run dev`
- Call Core directly (no proxy): set `VITE_API_BASE_URL=http://127.0.0.1:8080` when building or running Vite.

Endpoints used by the UI (see [`../docs/openapi-v0.yaml`](../docs/openapi-v0.yaml)):

- `GET /v1/airports`
- `POST /v1/collect`
- `POST /v1/import`
- `GET /v1/tracked-routes`, `POST /v1/tracked-routes`, and `DELETE /v1/tracked-routes?id=`
- `GET /v1/collect-times?tracked_route_id=`, `POST /v1/collect-times`, `PATCH /v1/collect-times`, and `DELETE /v1/collect-times?tracked_route_id=&time=`
- `GET /v1/collect-runs?tracked_route_id=`
- `GET /v1/fares/departures?origin=&destination=`
- `GET /v1/fares/history?origin=&destination=&departure_date=`
- `GET /v1/collections` and `GET /v1/collections?origin=&destination=`
- `GET /v1/collections/rows?source=&origin=&destination=&trip_type=&collected_at=`
- `DELETE /v1/collections?source=&origin=&destination=&trip_type=&collected_at=`
- `DELETE /v1/fares?origin=&destination=` and `DELETE /v1/fares`
