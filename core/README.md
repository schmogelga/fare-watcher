# Fare Watcher — Core

Java 21 + Gradle host for snapshot validation, SQLite ingest, aggregations, and the localhost HTTP API.

Run commands from this `core/` directory. Gradle `run` uses `core/` as the process working directory, so repo-root files are `../…`.

## Prerequisites

- JDK 21+
- For `POST /v1/collect`: Node.js 20+ on `PATH`, `cd ../scraper && npm install`, and Playwright Chromium for the default live path (`cd ../scraper && npx playwright install chromium`)

## Commands

```bash
./gradlew test
./gradlew build
./gradlew run   # version banner
```

Import one snapshot with the CLI (stop `serve` first if it already has the same database open). While `serve` is running, `POST /v1/import` imports every JSON snapshot currently in the incoming folder on that same connection:

```bash
./gradlew run --args='import ../docs/fixtures/snapshot-v1-valid.json --db ../data/fare-watcher.db --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Serve the API with explicit collect paths:

```bash
./gradlew run --args='serve --db ../data/fare-watcher.db --openapi ../docs/openapi-v0.yaml --node node --scraper ../scraper/bin/cli.js --incoming ../data/snapshots/incoming --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Listens on `http://127.0.0.1:8080` by default. Health: `GET /health`. OpenAPI: `GET /openapi.yaml`.

| Flag | Purpose |
| --- | --- |
| `--db` | SQLite file (default `data/fare-watcher.db` relative to the process cwd) |
| `--openapi` | Checked-in spec (default `../docs/openapi-v0.yaml` from `core/`) |
| `--node` | Node executable used to start the scraper (default `node`) |
| `--scraper` | Scraper CLI (default `../scraper/bin/cli.js` from `core/`) |
| `--incoming` | Snapshot drop folder (default `../data/snapshots/incoming` from `core/`) |
| `--processed` | Successful imports (default `../data/snapshots/processed` from `core/`) |
| `--quarantine` | Invalid snapshots (default `../data/snapshots/quarantine` from `core/`) |
| `--host` / `--port` | Bind address (default `127.0.0.1:8080`) |

## Collect

`POST /v1/collect` with JSON `{ "origin", "destination", "from_date", "to_date" }`:

1. Starts `node` + the scraper CLI for that inclusive window.
2. Reads the snapshot path the scraper prints.
3. Imports on the same SQLite connection `serve` already holds.

Core waits up to **300 seconds** for each scraper process. A timeout returns `504` with `Scraper process timed out after 300 seconds`. `200` means imported. `422` means the snapshot was quarantined. `503` means Node or the scraper path is missing. A scraper failure returns `502`. When `data/logs/scraper.log` has step lines, Core appends the last log lines to that Collect error so Control can show them.

If the scraper fails, including `Date calendar prices did not load`, Core retries the same Collect. Manual Collect and scheduled Collect both use this path. One Collect uses up to **3 attempts**. Core waits **20 seconds** before the second attempt and **60 seconds** before the third. Core launches one scraper process per attempt and passes `--attempt`. After the page and date calendar load, attempt 1 waits **60 seconds** for calendar prices. Attempt 2 uses **90 seconds**, and attempt 3 uses **120 seconds**. A successful snapshot import ends the retries. A quarantined snapshot is not retried. Each attempt is written into the saved scraper log, including the attempt number, the scraper wait used, the failure, and the wait before the next attempt. If every attempt fails, the Collect run stays a failure, with the last error and the full log.

Collect starts the CLI with origin, destination, dates, `--out-dir`, `--log-file`, and `--attempt`. Omitting `--fixture` selects the live Google Flights date-calendar path. Pass `--fixture` on the CLI (or start `serve` with `--node /bin/bash --scraper src/test/resources/collect/fixture-cli-scraper.sh` from `core/`) for offline collect. A live collect can fail if the site does not show calendar prices.

Each Collect is stored as a run with trigger `manual` or `scheduled`, status, and the filtered scraper log from that run, including every attempt. `GET /v1/tracked-routes` lists registered routes. `POST /v1/tracked-routes` registers origin, destination, and the inclusive window. `DELETE /v1/tracked-routes?id=` removes only that registration and stops future scheduled Collect for it. Imported fares and Collect runs stay. `GET /v1/collect-runs?tracked_route_id=` lists that route’s runs, newest first. After the tracking is gone, `GET /v1/collect-runs?origin=&destination=&from_date=&to_date=` or `GET /v1/collect-runs` still returns those runs and saved scraper logs.

`GET /v1/collect-times?tracked_route_id=` lists Collect times for one tracking. A new tracking starts with **10:00** and **16:00 America/Sao_Paulo**. `POST /v1/collect-times` with JSON `{ "tracked_route_id", "time": "HH:mm" }` adds one time. `PATCH /v1/collect-times` with JSON `{ "tracked_route_id", "from", "to" }` edits one existing time. `DELETE /v1/collect-times?tracked_route_id=&time=HH:mm` removes one time. A duplicate on the same tracking is rejected. At least one time stays. The times are stored in SQLite per tracking. Existing trackings keep the times previously saved on the shared list; if that list was never saved, those trackings use **10:00** and **16:00**.

While `serve` is running, Core Collects a tracked route only at that route’s saved America/Sao_Paulo times. Routes that share a time still run sequentially in registration order, through the same Collect path. Keep `serve` up for those slots. A missed slot is skipped. Scheduled Collect omits `--fixture`, matching Control **Collect fares**.

## Incoming import

`POST /v1/import` imports every JSON snapshot currently in `--incoming` on the `serve` SQLite connection. It uses the same rules as CLI `import`: valid files move to `--processed`, invalid files move to `--quarantine`, and re-import stays idempotent. Existing files in processed or quarantine stay in place. An empty incoming folder returns `200` with `imported_files`, `inserted_rows`, and `quarantined_files` all `0`.

Dashboard collect + history: [`../README.md`](../README.md#local-live-collect-dashboard). Offline fixture path: [`../README.md`](../README.md#local-fixture-path-offline). HTTP contract: [`../docs/openapi-v0.yaml`](../docs/openapi-v0.yaml).
