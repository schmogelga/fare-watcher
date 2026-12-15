import { normalizeFares } from "./normalize.js";

/**
 * @param {object} params
 * @param {import('./args.js').ScraperConfig} params.config
 * @param {import('./fixtureParser.js').RawFare[]} params.rawFares
 * @param {() => string} [params.now] returns ISO-8601 instant
 */
export function buildSnapshot({ config, rawFares, now = () => new Date().toISOString() }) {
  if (config.tripType !== "one_way") {
    throw new Error('trip_type must be "one_way" in schema v1');
  }

  const fares = normalizeFares(rawFares, {
    fromDate: config.fromDate,
    toDate: config.toDate,
  });

  const collectedAt = config.collectedAt ?? now();
  // Prefer trailing Z form for Instant.parse compatibility.
  const collected_at = collectedAt.endsWith("Z")
    ? collectedAt
    : new Date(collectedAt).toISOString();

  const snapshot = {
    schema_version: "1",
    collected_at,
    origin: config.origin,
    destination: config.destination,
    trip_type: config.tripType,
    source: config.source,
    currency: config.currency,
    fares,
  };

  assertSchemaShape(snapshot);
  return snapshot;
}

/**
 * Lightweight producer-side shape check (core ingest does full validation).
 * @param {object} snapshot
 */
export function assertSchemaShape(snapshot) {
  const required = [
    "schema_version",
    "collected_at",
    "origin",
    "destination",
    "trip_type",
    "source",
    "currency",
    "fares",
  ];
  for (const key of required) {
    if (snapshot[key] === undefined || snapshot[key] === null) {
      throw new Error(`Snapshot missing required field: ${key}`);
    }
  }
  if (snapshot.schema_version !== "1") {
    throw new Error('schema_version must be "1"');
  }
  if (snapshot.trip_type !== "one_way") {
    throw new Error('trip_type must be "one_way"');
  }
  if (!Array.isArray(snapshot.fares)) {
    throw new Error("fares must be an array");
  }

  const seen = new Set();
  for (const row of snapshot.fares) {
    if (!row || typeof row.departure_date !== "string" || typeof row.price !== "number") {
      throw new Error("Each fare needs departure_date (string) and price (number)");
    }
    if (row.price < 0) {
      throw new Error(`Negative price for ${row.departure_date}`);
    }
    if (seen.has(row.departure_date)) {
      throw new Error(`Duplicate departure_date before write: ${row.departure_date}`);
    }
    seen.add(row.departure_date);
  }
}

/**
 * Suggested filename from schema docs (not enforced by core).
 * @param {object} snapshot
 */
export function snapshotFileName(snapshot) {
  const stamp = snapshot.collected_at.replace(/[:.]/g, "-");
  return `${snapshot.source}_${snapshot.origin}-${snapshot.destination}_${stamp}.json`;
}
