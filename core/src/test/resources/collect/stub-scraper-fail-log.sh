#!/usr/bin/env bash
# Stub live scraper that fails after writing short step log lines. No network.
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
  echo "${prefix} filled origin and destination"
  echo "${prefix} opened the calendar"
  echo "${prefix} moved to the start date"
  echo "${prefix} prices did not appear"
  echo "<html>cookie=secret page dump</html>"
  echo "${prefix} last completed step: prices did not appear"
  echo "${prefix} error: Date calendar prices did not load"
} > "$log_file"

echo "${prefix} opened the page" >&2
echo "Scrape failed: Date calendar prices did not load" >&2
exit 1
