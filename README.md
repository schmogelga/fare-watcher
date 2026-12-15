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
./gradlew test  # schema v1 validator + producer rules
./gradlew build
./gradlew run   # prints version banner
```

Snapshot contract (M1): see [`docs/snapshot-schema-v1.md`](./docs/snapshot-schema-v1.md). Fixtures live under `docs/fixtures/`; core rejects invalid payloads and duplicate `departure_date` rows. Scrapers should emit one (min) price per date via `FareProducerRules`.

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

Empty snapshot folders (tracked via `.gitkeep`):

- `data/snapshots/incoming/` — scraper output (later)
- `data/snapshots/processed/` — after successful import (later)
- `data/snapshots/quarantine/` — invalid payloads (later)

Do not commit real SQLite DBs or live scrape outputs; local artifacts under `data/` are gitignored. Checked-in golden fixtures under `docs/fixtures/` are intentional.
