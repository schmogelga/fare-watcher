import { readFile } from "node:fs/promises";

/**
 * @typedef {object} RawFare
 * @property {string} departureDate
 * @property {number} price
 * @property {string | undefined} currency
 */

/**
 * Parse offline HTML fixture fare rows.
 *
 * Expected markup (one or more):
 *   <… class="fare-result" data-departure-date="YYYY-MM-DD" data-price="1234.5"
 *       data-currency="BRL" …>
 *
 * Does not perform any network I/O.
 *
 * @param {string} html
 * @returns {RawFare[]}
 */
export function parseFixtureHtml(html) {
  if (typeof html !== "string") {
    throw new Error("HTML fixture must be a string");
  }

  const fares = [];
  const tagRe = /<[^>]*\bfare-result\b[^>]*>/gi;
  let match;
  while ((match = tagRe.exec(html)) !== null) {
    const tag = match[0];
    const departureDate = attr(tag, "data-departure-date");
    const priceRaw = attr(tag, "data-price");
    if (!departureDate || priceRaw === null) {
      throw new Error(`fare-result missing data-departure-date or data-price near: ${tag.slice(0, 80)}`);
    }
    if (!/^\d{4}-\d{2}-\d{2}$/.test(departureDate)) {
      throw new Error(`Invalid data-departure-date: ${departureDate}`);
    }
    const price = Number(priceRaw);
    if (!Number.isFinite(price)) {
      throw new Error(`Invalid data-price: ${priceRaw}`);
    }
    const currency = attr(tag, "data-currency") ?? undefined;
    fares.push({ departureDate, price, currency });
  }

  return fares;
}

/**
 * @param {string} path
 * @returns {Promise<RawFare[]>}
 */
export async function parseFixtureFile(path) {
  const html = await readFile(path, "utf8");
  return parseFixtureHtml(html);
}

/**
 * @param {string} tag
 * @param {string} name
 * @returns {string | null}
 */
function attr(tag, name) {
  const re = new RegExp(`${name}\\s*=\\s*("([^"]*)"|'([^']*)')`, "i");
  const m = tag.match(re);
  if (!m) {
    return null;
  }
  return m[2] ?? m[3] ?? null;
}
