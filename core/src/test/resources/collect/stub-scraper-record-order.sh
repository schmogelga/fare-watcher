#!/usr/bin/env bash
# Stub scraper that records Collect order and writes a unique snapshot. No network.
set -euo pipefail

origin=""
destination=""
from_date=""
to_date=""
out_dir=""
log_file=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --origin) origin="$2"; shift 2 ;;
    --destination) destination="$2"; shift 2 ;;
    --from-date) from_date="$2"; shift 2 ;;
    --to-date) to_date="$2"; shift 2 ;;
    --out-dir) out_dir="$2"; shift 2 ;;
    --log-file) log_file="$2"; shift 2 ;;
    --fixture)
      echo "scheduled Collect must use the live CLI default without --fixture" >&2
      exit 1
      ;;
    *) shift ;;
  esac
done

if [[ -z "$origin" || -z "$destination" || -z "$from_date" || -z "$to_date" || -z "$out_dir" ]]; then
  echo "stub scraper missing required flags" >&2
  exit 1
fi

mkdir -p "$out_dir"
if [[ -n "$log_file" ]]; then
  mkdir -p "$(dirname "$log_file")"
  echo "${origin}-${destination} ${from_date} ${to_date} opened the page" > "$log_file"
fi

order_file="$out_dir/.collect-order"
echo "${origin} ${destination} ${from_date} ${to_date}" >> "$order_file"

count_file="$out_dir/.collect-count"
n=0
if [[ -f "$count_file" ]]; then
  n="$(cat "$count_file")"
fi
n=$((n + 1))
echo "$n" > "$count_file"
collected_at="$(printf '2026-12-15T14:%02d:00Z' "$n")"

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
