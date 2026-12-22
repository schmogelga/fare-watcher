#!/usr/bin/env bash
# Live CLI dispatch with a stubbed calendar sample. No network and no live site.
set -euo pipefail

dir="$(cd "$(dirname "$0")" && pwd)"
repo=""
while [[ "$dir" != "/" ]]; do
  if [[ -f "$dir/scraper/bin/cli.js" ]]; then
    repo="$dir"
    break
  fi
  dir="$(dirname "$dir")"
done
if [[ -z "$repo" ]]; then
  echo "live-sample CLI wrapper could not find scraper/bin/cli.js" >&2
  exit 1
fi

export FARE_WATCHER_LIVE_SAMPLE="$repo/scraper/fixtures/live-sample.json"
exec node "$repo/scraper/bin/cli.js" "$@"
