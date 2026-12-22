#!/usr/bin/env bash
# Example scheduler hook (M6.5): fixture scrape → core single-file import.
# Adjust origin/destination/date window for your route.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ORIGIN="${ORIGIN:-POA}"
DESTINATION="${DESTINATION:-LIS}"
FROM_DATE="${FROM_DATE:-2027-09-01}"
TO_DATE="${TO_DATE:-2027-10-31}"

LINE="$("$ROOT/scraper/bin/cli.js" \
  --origin "$ORIGIN" \
  --destination "$DESTINATION" \
  --from-date "$FROM_DATE" \
  --to-date "$TO_DATE" \
  --fixture "$ROOT/scraper/fixtures/sample-results.html")"
echo "$LINE"
OUT="$(printf '%s\n' "$LINE" | sed -n 's/^Wrote snapshot ([0-9]* fares): //p')"
if [[ -z "$OUT" || ! -f "$OUT" ]]; then
  echo "scrape-and-import: could not resolve snapshot path from scraper output" >&2
  exit 1
fi

cd "$ROOT/core"
./gradlew -q run --args="import ${OUT} --db ../data/fare-watcher.db --processed ../data/snapshots/processed --quarantine ../data/snapshots/quarantine"
