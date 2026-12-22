#!/usr/bin/env bash
# Stub scraper that writes an invalid snapshot (missing currency).
set -euo pipefail

origin=""
destination=""
out_dir=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --origin) origin="$2"; shift 2 ;;
    --destination) destination="$2"; shift 2 ;;
    --out-dir) out_dir="$2"; shift 2 ;;
    *) shift ;;
  esac
done

mkdir -p "$out_dir"
path="$out_dir/invalid_${origin}-${destination}.json"
cat > "$path" <<EOF
{
  "schema_version": "1",
  "collected_at": "2026-12-15T14:30:00Z",
  "origin": "${origin}",
  "destination": "${destination}",
  "trip_type": "one_way",
  "source": "playwright-generic",
  "fares": [
    { "departure_date": "2027-09-10", "price": 1000.0 }
  ]
}
EOF
echo "Wrote snapshot (1 fares): ${path}"
