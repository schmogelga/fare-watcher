/**
 * CLI argument parsing for the fare-watcher scraper.
 */

import path from "node:path";
import { fileURLToPath } from "node:url";
import { defaultLogFile } from "./scrapeLog.js";
import { DEFAULT_PRICE_WAIT_MS, priceWaitMsForAttempt } from "./priceWait.js";

const DEFAULT_SOURCE = "playwright-generic";
const DEFAULT_CURRENCY = "BRL";
const DEFAULT_TRIP_TYPE = "one_way";
const SCRAPER_ROOT = path.join(path.dirname(fileURLToPath(import.meta.url)), "..");

/**
 * @typedef {object} ScraperConfig
 * @property {string} origin
 * @property {string} destination
 * @property {string} fromDate YYYY-MM-DD inclusive
 * @property {string} toDate YYYY-MM-DD inclusive
 * @property {"fixture" | "live"} mode fixture when --fixture is set; live when omitted
 * @property {string | null} fixturePath HTML fixture path in fixture mode; null in live mode
 * @property {string} outDir directory for snapshot output (incoming/)
 * @property {string} source
 * @property {string} currency
 * @property {string} tripType
 * @property {string | null} collectedAt ISO-8601 instant override (tests)
 * @property {string} logFile live-collect step log path
 * @property {number} attempt Collect attempt number (1, 2, or 3). Default 1.
 * @property {number} priceWaitMs milliseconds to wait for calendar prices on this attempt
 */

/**
 * @param {string[]} argv process.argv.slice(2)
 * @returns {{ help?: true, version?: true, config?: ScraperConfig }}
 */
export function parseArgs(argv) {
  if (argv.includes("--help") || argv.includes("-h")) {
    return { help: true };
  }
  if (argv.includes("--version") || argv.includes("-V")) {
    return { version: true };
  }

  const flags = {};
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (!arg.startsWith("--")) {
      throw new Error(`Unexpected argument: ${arg}`);
    }
    const key = arg.slice(2);
    const next = argv[i + 1];
    if (next === undefined || next.startsWith("--")) {
      throw new Error(`Missing value for --${key}`);
    }
    flags[key] = next;
    i++;
  }

  const required = ["origin", "destination", "from-date", "to-date"];
  for (const name of required) {
    if (!flags[name] || String(flags[name]).trim() === "") {
      throw new Error(`Missing required option: --${name}`);
    }
  }

  const origin = normalizeAirport(flags.origin);
  const destination = normalizeAirport(flags.destination);
  const fromDate = requireDate(flags["from-date"], "--from-date");
  const toDate = requireDate(flags["to-date"], "--to-date");
  if (fromDate > toDate) {
    throw new Error("--from-date must be on or before --to-date");
  }

  const attempt = parseAttempt(flags.attempt);
  const priceWaitMs = flags.fixture ? DEFAULT_PRICE_WAIT_MS : priceWaitMsForAttempt(attempt);

  return {
    config: {
      origin,
      destination,
      fromDate,
      toDate,
      mode: flags.fixture ? "fixture" : "live",
      fixturePath: flags.fixture ?? null,
      outDir: flags["out-dir"] ?? defaultOutDir(),
      source: flags.source ?? DEFAULT_SOURCE,
      currency: (flags.currency ?? DEFAULT_CURRENCY).toUpperCase(),
      tripType: flags["trip-type"] ?? DEFAULT_TRIP_TYPE,
      collectedAt: flags["collected-at"] ?? null,
      logFile: flags["log-file"] ?? defaultLogFile(),
      attempt,
      priceWaitMs,
    },
  };
}

function parseAttempt(value) {
  if (value === undefined || value === null || String(value).trim() === "") {
    return 1;
  }
  const text = String(value).trim();
  if (!/^[123]$/.test(text)) {
    throw new Error("--attempt must be 1, 2, or 3");
  }
  return Number(text);
}

function normalizeAirport(code) {
  const value = String(code).trim().toUpperCase();
  if (!/^[A-Z]{3}$/.test(value)) {
    throw new Error(`Airport code must be 3 letters: ${code}`);
  }
  return value;
}

function requireDate(value, label) {
  const text = String(value).trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text)) {
    throw new Error(`${label} must be YYYY-MM-DD`);
  }
  const parsed = new Date(`${text}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== text) {
    throw new Error(`${label} is not a valid calendar date`);
  }
  return text;
}

function defaultOutDir() {
  return path.join(SCRAPER_ROOT, "..", "data", "snapshots", "incoming");
}

export function printHelp(version) {
  return `fare-watcher-scraper ${version}

Emit a schema v1 snapshot. Pass --fixture for the offline HTML path (no network, no browser). Omitting --fixture selects the live calendar path.

Usage:
  fare-watcher-scraper --origin POA --destination LIS \\
    --from-date 2027-09-01 --to-date 2027-10-31 --fixture scraper/fixtures/sample-results.html [options]

Required:
  --origin <IATA>         Origin airport code
  --destination <IATA>    Destination airport code
  --from-date <YYYY-MM-DD> Start of departure date window (inclusive)
  --to-date <YYYY-MM-DD>   End of departure date window (inclusive)

Options:
  --fixture <path>        Offline HTML fixture path; omit to select the live path
  --out-dir <path>        Output directory (default: data/snapshots/incoming/)
  --source <id>           Snapshot source id (default: playwright-generic)
  --currency <code>       ISO 4217 currency (default: BRL)
  --trip-type <type>      Trip type (default: one_way)
  --collected-at <iso>    Override collected_at instant (tests / dry-run)
  --log-file <path>       Live step log (default: data/logs/scraper.log)
  --attempt <1|2|3>       Collect attempt (default: 1). Later attempts wait longer for calendar prices
  -h, --help              Show this help and exit
  -V, --version           Print version and exit

Example:
  fare-watcher-scraper --origin POA --destination LIS \\
    --from-date 2027-09-01 --to-date 2027-10-31 \\
    --fixture scraper/fixtures/sample-results.html
`;
}
