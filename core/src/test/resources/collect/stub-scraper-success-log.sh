#!/usr/bin/env bash
# Stub scraper that writes a snapshot and short step log lines. No network.
set -euo pipefail

origin=""
destination=""
from_date=""
to_date=""
out_dir=""
log_file=""
collected_at="${STUB_COLLECTED_AT:-2026-12-15T14:30:00Z}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --origin) origin="$2"; shift 2 ;;
    --destination) destination="$2"; shift 2 ;;
    --from-date) from_date="$2"; shift 2 ;;
    --to-date) to_date="$2"; shift 2 ;;
    --out-dir) out_dir="$2"; shift 2 ;;
    --log-file) log_file="$2"; shift 2 ;;
    --collected-at) collected_at="$2"; shift 2 ;;
    *) shift ;;
  esac
done

if [[ -z "$origin" || -z "$destination" || -z "$from_date" || -z "$to_date" || -z "$out_dir" || -z "$log_file" ]]; then
  echo "stub scraper missing required flags" >&2
  exit 1
fi

mkdir -p "$out_dir" "$(dirname "$log_file")"
prefix="${origin}-${destination} ${from_date} ${to_date}"
{
  echo "${prefix} opened the page"
  echo "${prefix} selected one-way"
  echo "<html>cookie=secret page dump</html>"
  echo "${prefix} kept 1 day"
} > "$log_file"

stamp="${collected_at//[:.]/-}"
path="$out_dir/playwright-generic_${origin}-${destination}_${stamp}.json"
cat > "$path" <<EOF
{
  "schema_version": "1",
  "collected_at": "${collected_at}",
  "origin": "${origin}",
  "destination": "${destination}",
  "trip_type": "one_way",
  "source": "playwright-generic",
  "currency": "BRL",
  "fares": [
    { "departure_date": "${from_date}", "price": 1000.0 }
  ]
}
EOF
echo "Wrote snapshot (1 fares): ${path}"
