#!/usr/bin/env bash
# Stub scraper that fails the first Collect attempt, then writes a snapshot. No network.
set -euo pipefail

origin=""
destination=""
from_date=""
to_date=""
out_dir=""
log_file=""
attempt="1"
collected_at="${STUB_COLLECTED_AT:-2026-12-15T14:30:00Z}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --origin) origin="$2"; shift 2 ;;
    --destination) destination="$2"; shift 2 ;;
    --from-date) from_date="$2"; shift 2 ;;
    --to-date) to_date="$2"; shift 2 ;;
    --out-dir) out_dir="$2"; shift 2 ;;
    --log-file) log_file="$2"; shift 2 ;;
    --attempt) attempt="$2"; shift 2 ;;
    *) shift ;;
  esac
done

if [[ -z "$origin" || -z "$destination" || -z "$from_date" || -z "$to_date" || -z "$out_dir" ]]; then
  echo "stub scraper missing required flags" >&2
  exit 1
fi

mkdir -p "$out_dir"
count_file="$out_dir/.collect-attempts"
n=0
if [[ -f "$count_file" ]]; then
  n="$(cat "$count_file")"
fi
n=$((n + 1))
echo "$n" > "$count_file"
printf '%s\n' "$attempt" >> "$out_dir/.collect-attempt-args"

wait_seconds=60
if [[ "$attempt" == "2" ]]; then
  wait_seconds=90
elif [[ "$attempt" == "3" ]]; then
  wait_seconds=120
fi

if [[ -n "$log_file" ]]; then
  mkdir -p "$(dirname "$log_file")"
  prefix="${origin}-${destination} ${from_date} ${to_date}"
  {
    echo "${prefix} attempt ${attempt} calendar-price wait ${wait_seconds} seconds"
    echo "${prefix} opened the page"
  } > "$log_file"
fi

if [[ "$n" -lt 2 ]]; then
  if [[ -n "$log_file" ]]; then
    prefix="${origin}-${destination} ${from_date} ${to_date}"
    {
      echo "${prefix} prices did not appear"
      echo "${prefix} error: Date calendar prices did not load"
    } >> "$log_file"
  fi
  echo "Scrape failed: Date calendar prices did not load" >&2
  exit 1
fi

if [[ -n "$log_file" ]]; then
  prefix="${origin}-${destination} ${from_date} ${to_date}"
  echo "${prefix} kept 1 day" >> "$log_file"
fi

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
