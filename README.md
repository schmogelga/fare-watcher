# fare-watcher

Personal flight fare tracker with a modular core and pluggable connectors.

Monorepo layout (MVP skeleton — no product logic yet):

| Path | Role |
| --- | --- |
| `core/` | Java + Gradle domain/API host |
| `dashboard/` | Vite + React + TypeScript UI |
| `scraper/` | Node + Playwright collector CLI |
| `data/snapshots/` | Snapshot file store (`incoming/`, `processed/`, `quarantine/`) |

License: [MIT](./LICENSE).

## Prerequisites

- **Core:** JDK 21+, uses the Gradle Wrapper (`./gradlew`)
- **Dashboard / scraper:** Node.js 20+ and npm

## Build & run (per package)

### Core (`core/`)

```bash
cd core
./gradlew build
./gradlew run   # prints version banner
```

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

Do not commit real SQLite DBs or snapshot JSON; local artifacts are gitignored.
