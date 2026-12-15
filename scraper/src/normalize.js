/**
 * Producer-side normalization: one fare row per departure_date (minimum price).
 * Mirrors core FareProducerRules for schema v1.
 *
 * @param {import('./fixtureParser.js').RawFare[]} fares
 * @param {{ fromDate: string, toDate: string }} window
 * @returns {{ departure_date: string, price: number, currency?: string }[]}
 */
export function normalizeFares(fares, window) {
  const { fromDate, toDate } = window;
  /** @type {Map<string, { departure_date: string, price: number, currency?: string }>} */
  const byDate = new Map();

  for (const fare of fares) {
    if (fare.departureDate < fromDate || fare.departureDate > toDate) {
      continue;
    }
    if (fare.price < 0) {
      throw new Error(`Negative price for ${fare.departureDate}`);
    }

    const existing = byDate.get(fare.departureDate);
    if (!existing || fare.price < existing.price) {
      const row = {
        departure_date: fare.departureDate,
        price: fare.price,
      };
      if (fare.currency) {
        row.currency = fare.currency.toUpperCase();
      }
      byDate.set(fare.departureDate, row);
    }
  }

  return [...byDate.values()].sort((a, b) =>
    a.departure_date.localeCompare(b.departure_date),
  );
}
