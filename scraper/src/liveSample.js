/**
 * Parse a stubbed live calendar sample used by offline tests.
 * Production live collect does not read this file unless tests inject it.
 *
 * Shape:
 * {
 *   "currency": "USD",
 *   "days": [
 *     { "departureDate": "2027-09-10", "price": 812.0 },
 *     { "departureDate": "2027-09-11" }
 *   ]
 * }
 *
 * Days without a usable price are omitted.
 *
 * @param {unknown} payload
 * @returns {{ currency: string, rawFares: import('./fixtureParser.js').RawFare[] }}
 */
export function parseLiveSample(payload) {
  if (!payload || typeof payload !== "object") {
    throw new Error("Live sample must be an object");
  }
  const currency = String(payload.currency ?? "")
    .trim()
    .toUpperCase();
  if (!/^[A-Z]{3}$/.test(currency)) {
    throw new Error("Live sample currency must be a 3-letter ISO code");
  }
  if (!Array.isArray(payload.days)) {
    throw new Error("Live sample days must be an array");
  }

  const rawFares = [];
  for (const day of payload.days) {
    if (!day || typeof day !== "object") {
      throw new Error("Live sample day must be an object");
    }
    const departureDate = String(day.departureDate ?? "").trim();
    if (!/^\d{4}-\d{2}-\d{2}$/.test(departureDate)) {
      throw new Error(`Invalid live sample departureDate: ${departureDate}`);
    }
    if (day.price === undefined || day.price === null || day.price === "") {
      continue;
    }
    const price = Number(day.price);
    if (!Number.isFinite(price) || price < 0) {
      throw new Error(`Invalid live sample price for ${departureDate}`);
    }
    rawFares.push({
      departureDate,
      price,
      currency: day.currency ? String(day.currency).toUpperCase() : currency,
    });
  }

  return { currency, rawFares };
}

/**
 * @param {string} filePath
 */
export async function readLiveSampleFile(filePath) {
  const { readFile } = await import("node:fs/promises");
  const payload = JSON.parse(await readFile(filePath, "utf8"));
  return parseLiveSample(payload);
}
