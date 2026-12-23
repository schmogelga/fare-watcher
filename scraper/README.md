# @fare-watcher/scraper

Node CLI that emits **schema v1** fare snapshots. Pass `--fixture` for the offline HTML path (no network, no browser). Omitting `--fixture` selects the live path, which reads per-day prices from the Google Flights date calendar at `https://www.google.com/travel/flights`.

Core `serve` starts this CLI on `POST /v1/collect` (dashboard **Control** → **Collect fares**) without `--fixture`. Run `npm install` here before collect. Live collect also needs Playwright Chromium. Local paths: [`../README.md`](../README.md#local-live-collect-dashboard) and [`../README.md`](../README.md#local-fixture-path-offline).

## Quick start

```bash
cd scraper
npm install
npx playwright install chromium
npm test
node bin/cli.js --help
```

`npm test` stays offline: no network and no browser. Automated tests use the HTML fixture or a stubbed live sample and do not open the live site.

On Linux, if Chromium fails to start because system libraries are missing:

```bash
npx playwright install --with-deps chromium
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

Manual live collect for one route and window (Playwright Chromium required):

```bash
node bin/cli.js \
  --origin POA \
  --destination LIS \
  --from-date 2027-09-10 \
  --to-date 2027-09-12
```

Writes `data/snapshots/incoming/{source}_{origin}-{destination}_{collected_at}.json`. Success stdout is `Wrote snapshot (N fares): <path>`. Import that file with Core, or use dashboard **Collect fares**.

## Live calendar notes

- Live fares come from the Google Flights **date calendar**. Each calendar day with a price becomes one snapshot row for that `departure_date`.
- Search requires origin and destination.
- Dates in the inclusive window with no calendar price are omitted.
- A live run records the currency the page shows. `--currency` applies to the fixture path (default `BRL`). Calendar day cells may show a grouped amount such as `5.620` with no currency mark; the collector still stores that price and takes the currency from the page.
- Search is anonymous. The repo stores no account credentials, cookies, or card data.
- There is no paid fare API.
- Snapshot schema v1 is unchanged.
- A live collect can fail if the site does not show calendar prices. Failure exits non-zero and does not write a success snapshot. When that wait fails, the error and the scraper log include the last calendar dialog `innerText` the scraper read, and `textContent` when it differs.
- After the Google Flights page and the date calendar load, the live path waits for calendar prices before treating missing amounts as failure. `--attempt 1` (the default) waits **60 seconds**. `--attempt 2` waits **90 seconds**, and `--attempt 3` waits **120 seconds**. Core may retry a failed Collect by launching this CLI again. The scraper still does one search per process.
- A live collect writes one short line per step to stderr and to `data/logs/scraper.log` (override with `--log-file`): the attempt number, the calendar-price wait used, opened the page, selected one-way, filled origin and destination, opened the calendar, moved to the start date, and whether prices appeared. Each live collect replaces that log file with the current run. Success also logs how many days were kept and the page currency. Failure logs the last completed step and the error text. Lines contain only route, dates, step, and error. Fixture collect and stubbed live samples stay quieter.
- Automated tests stay on fixtures and stubbed samples. They do not hit the live site.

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
| `--currency` | no | Fixture root currency (default `BRL`). Live runs record the page currency |
| `--collected-at` | no | Override ISO-8601 instant (tests / reproducible dry-runs) |
| `--log-file` | no | Live step log path (default `../data/logs/scraper.log`) |
| `--attempt` | no | Collect attempt `1`, `2`, or `3` (default `1`). Later attempts wait longer for calendar prices |

Producer rules: at most one fare per `departure_date` (minimum price); rows outside the date window are dropped; live dates with no calendar price are omitted.

## HTML fixture contract

Results use `class="fare-result"` plus:

- `data-departure-date="YYYY-MM-DD"`
- `data-price="1234.5"`
- `data-currency="BRL"` (optional)

See `fixtures/sample-results.html`.

## Scheduler hook (M6.5)

Tracked-route Collect runs inside Core `serve` at each tracking’s saved America/Sao_Paulo times. A new tracking starts with 10:00 and 16:00. Keep `serve` up for those slots. See [`../README.md`](../README.md#tracked-routes).

For a cron/systemd collect that does not go through `serve`, Core can still import **one snapshot file** at a time (`import <path>`). Capture the path the scraper prints, then import it. Stop `serve` first if it already has `data/fare-watcher.db` open. Do not use this CLI import path as the tracking runner while `serve` holds the same database.

The checked-in example below is a **fixture dry-run**: it passes `--fixture`, so the job needs no browser and does not hit the live site. To schedule a live collect instead, drop `--fixture` from the CLI line, install Playwright Chromium on that machine, and keep origin, destination, and the date window. Either path is enough when the chosen path is the one the script actually runs.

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

Round-trip search, paid fare APIs, stored login, and additional live sites stay out of this CLI. Use `--fixture` for offline tests.
