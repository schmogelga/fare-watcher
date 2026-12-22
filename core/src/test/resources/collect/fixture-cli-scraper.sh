#!/usr/bin/env bash
# Offline fixture collect through the real scraper CLI. No network.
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
  echo "fixture CLI wrapper could not find scraper/bin/cli.js" >&2
  exit 1
fi

exec node "$repo/scraper/bin/cli.js" \
  --fixture "$repo/scraper/fixtures/sample-results.html" \
  "$@"
