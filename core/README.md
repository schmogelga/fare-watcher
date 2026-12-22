# Fare Watcher — Core

Java 21 + Gradle host for snapshot validation, SQLite ingest, aggregations, and the localhost HTTP API.

Run commands from this `core/` directory. Gradle `run` uses `core/` as the process working directory, so repo-root files are `../…`.

## Prerequisites

- JDK 21+
- For `POST /v1/collect`: Node.js 20+ on `PATH`, and `cd ../scraper && npm install`

## Commands

```bash
./gradlew test
./gradlew build
./gradlew run   # version banner
```

Import one snapshot (stop `serve` first if it already has the same database open):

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

Core waits up to **180 seconds** for the scraper process. A timeout returns `504` with `Scraper process timed out after 180 seconds`. `200` means imported. `422` means the snapshot was quarantined. `503` means Node or the scraper path is missing.

Collect starts the CLI with origin, destination, dates, and `--out-dir`. Omitting `--fixture` selects the live calendar path. Pass `--fixture` on the CLI (or point `--scraper` at a wrapper that adds `--fixture`) for offline collect.

Dashboard collect + history: [`../README.md`](../README.md#local-fixture-collect-dashboard). HTTP contract: [`../docs/openapi-v0.yaml`](../docs/openapi-v0.yaml).
