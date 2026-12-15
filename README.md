# fare-watcher

Personal flight fare tracker with a modular core and pluggable connectors.

Monorepo layout:

| Path | Role |
| --- | --- |
| `core/` | Java + Gradle domain/API host (snapshot validator) |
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
./gradlew test  # schema v1 validator + ingest integration tests
./gradlew build
./gradlew run   # prints version banner
```

From the **repo root**, import one snapshot into SQLite (valid → `processed/`, invalid → `quarantine/`, re-import is idempotent):

```bash
cd core
./gradlew run --args='import ../docs/fixtures/snapshot-v1-valid.json --db ../data/fare-watcher.db --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine'
```

Snapshot contract (M1): see [`docs/snapshot-schema-v1.md`](./docs/snapshot-schema-v1.md). Fixtures live under `docs/fixtures/`; core rejects invalid payloads and duplicate `departure_date` rows. Scrapers should emit one (min) price per date via `FareProducerRules`. Persistence (M2): raw `fare_points` in SQLite with a unique key on `(source, origin, destination, trip_type, collected_at, departure_date)`.

### Dashboard (`dashboard/`)

```bash
cd dashboard
npm install
npm run build
npm run dev     # local Vite dev server
```

### Scraper (`scraper/`)

```bash
cd scraper
npm install
node bin/cli.js --help
node bin/cli.js --version
```

Playwright is declared as a dependency; M0 does **not** run a live scrape.

## Data directories

Snapshot folders (tracked via `.gitkeep`) and SQLite DB:

- `data/snapshots/incoming/` — scraper / manual drop for import
- `data/snapshots/processed/` — after successful import
- `data/snapshots/quarantine/` — invalid payloads (no DB insert)
- `data/fare-watcher.db` — SQLite (created on first import; gitignored)

Do not commit real SQLite DBs or live scrape outputs; local artifacts under `data/` are gitignored. Checked-in golden fixtures under `docs/fixtures/` are intentional.
