# @fare-watcher/scraper

Node CLI that emits **schema v1** fare snapshots. Pass `--fixture` for the offline HTML path (no network, no browser). Omitting `--fixture` selects the live path, which reads per-day prices from the Google Flights date calendar.

Core `serve` starts this CLI on `POST /v1/collect` (dashboard **Control** → **Collect fares**). Run `npm install` here before collect. Local path: [`../README.md`](../README.md#local-fixture-collect-dashboard).

## Quick start

```bash
cd scraper
npm install
npm test
node bin/cli.js --help
```

Collect into the repo’s incoming drop folder (default out-dir) on the fixture path:

```bash
node bin/cli.js \
  --origin POA \
  --destination LIS \
  --from-date 2027-09-01 \
  --to-date 2027-10-31 \
  --fixture fixtures/sample-results.html
```

Writes `data/snapshots/incoming/{source}_{origin}-{destination}_{collected_at}.json`.

## CLI

| Flag | Required | Description |
| --- | --- | --- |
| `--origin` | yes | IATA origin (uppercased) |
| `--destination` | yes | IATA destination |
| `--from-date` | yes | Window start `YYYY-MM-DD` (inclusive) |
| `--to-date` | yes | Window end `YYYY-MM-DD` (inclusive) |
| `--fixture` | no | Offline HTML fixture path. Omit to select the live path |
| `--out-dir` | no | Snapshot directory (default `../data/snapshots/incoming`) |
| `--source` | no | Snapshot `source` id (default `playwright-generic`) |
| `--currency` | no | Root currency (default `BRL`) |
| `--collected-at` | no | Override ISO-8601 instant (tests / reproducible dry-runs) |

Producer rules: at most one fare per `departure_date` (minimum price); rows outside the date window are dropped.

## HTML fixture contract

Results use `class="fare-result"` plus:

- `data-departure-date="YYYY-MM-DD"`
- `data-price="1234.5"`
- `data-currency="BRL"` (optional)

See `fixtures/sample-results.html`.

## Scheduler hook (M6.5)

For a cron/systemd collect that does not go through `serve`, Core can still import **one snapshot file** at a time (`import <path>`). Capture the path the scraper prints, then import it. Stop `serve` first if it already has `data/fare-watcher.db` open.

Helper script sketch (`scripts/scrape-and-import.sh`):

```bash
#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$("$ROOT/scraper/bin/cli.js" \
  --origin POA --destination LIS \
  --from-date 2027-09-01 --to-date 2027-10-31 \
  --fixture "$ROOT/scraper/fixtures/sample-results.html" \
  | tee -a /var/log/fare-watcher-scraper.log \
  | sed -n 's/^Wrote snapshot ([0-9]* fares): //p' | tail -n1)"
test -n "$OUT"
cd "$ROOT/core"
./gradlew -q run --args="import ${OUT} --db ../data/fare-watcher.db --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine"
```

Example **cron** (daily 06:15):

```cron
# m h dom mon dow command
15 6 * * * /path/to/fare-watcher/scripts/scrape-and-import.sh
```

Example **systemd** user service (`fare-watcher-scrape.service`):

```ini
[Unit]
Description=Fare Watcher scrape (fixture) then import

[Service]
Type=oneshot
ExecStart=%h/src/fare-watcher/scripts/scrape-and-import.sh
```

Pair with a `.timer` (`OnCalendar=*-*-* 06:15:00`). Adjust paths and date window for your route.

Dry-run without touching the shared data dir:

```bash
node bin/cli.js --origin POA --destination LIS \
  --from-date 2027-09-01 --to-date 2027-10-31 \
  --fixture fixtures/sample-results.html \
  --out-dir /tmp/fw-incoming \
  --collected-at 2026-12-15T14:30:00Z
```

## Out of scope here

The live path is selected when `--fixture` is omitted. Automated tests use a stubbed live sample and do not open the live site. Use `--fixture` for offline tests.
