const MONTHS = {
  january: "01",
  february: "02",
  march: "03",
  april: "04",
  may: "05",
  june: "06",
  july: "07",
  august: "08",
  september: "09",
  october: "10",
  november: "11",
  december: "12",
};

const DATE_RE =
  /\b(?:Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday),?\s+(January|February|March|April|May|June|July|August|September|October|November|December)\s+(\d{1,2}),\s+(\d{4})\b/i;

const CURRENCY_MARK = String.raw`(?:R\$|US\$|\$|€|£|¥)`;
const GROUPED_NUMBER = String.raw`[0-9]{1,3}(?:[.,][0-9]{3})+(?:[.,][0-9]{1,2})?`;
const MARKED_NUMBER = String.raw`${CURRENCY_MARK}\s*(${GROUPED_NUMBER}|[0-9]+(?:[.,][0-9]{1,2})?)`;
const BARE_GROUPED_NUMBER = String.raw`(?<![0-9.,])(${GROUPED_NUMBER})(?![0-9])`;
const PRICE_RE = new RegExp(`${MARKED_NUMBER}|${BARE_GROUPED_NUMBER}`, "g");
const LOADED_PRICE_RE = new RegExp(
  String.raw`${CURRENCY_MARK}\s*\d|(?<![0-9.,])${GROUPED_NUMBER}(?![0-9])`,
);

/**
 * Parse a calendar day label into YYYY-MM-DD.
 * @param {string} label
 * @returns {string | null}
 */
export function parseCalendarDate(label) {
  if (typeof label !== "string") {
    return null;
  }
  const match = label.match(DATE_RE);
  if (!match) {
    return null;
  }
  const month = MONTHS[match[1].toLowerCase()];
  const day = String(Number(match[2])).padStart(2, "0");
  return `${match[3]}-${month}-${day}`;
}

/**
 * True when calendar text shows a currency-marked price or a bare grouped
 * amount such as 5.620 or 8,050.
 * @param {string} text
 * @returns {boolean}
 */
export function calendarPricesLoaded(text) {
  if (typeof text !== "string") {
    return false;
  }
  return LOADED_PRICE_RE.test(text.replace(/\s+/g, " "));
}

/**
 * Extract a non-negative major-unit price from visible calendar text.
 * Currency-marked amounts win over a bare grouped number on the same cell.
 * @param {string} text
 * @returns {number | null}
 */
export function parseCalendarPrice(text) {
  if (typeof text !== "string") {
    return null;
  }
  const compact = text.replace(/\s+/g, " ").trim();
  if (!compact) {
    return null;
  }

  let marked = null;
  let bare = null;
  for (const match of compact.matchAll(PRICE_RE)) {
    const raw = match[1] ?? match[2];
    if (!raw) {
      continue;
    }
    const normalized = normalizePriceNumber(raw);
    if (!Number.isFinite(normalized)) {
      continue;
    }
    if (match[1]) {
      marked = normalized;
    } else {
      bare = normalized;
    }
  }
  return marked ?? bare;
}

function normalizePriceNumber(raw) {
  const value = raw.trim();
  if (/^\d{1,3}(\.\d{3})+,\d{1,2}$/.test(value)) {
    return Number(value.replace(/\./g, "").replace(",", "."));
  }
  if (/^\d{1,3}(\.\d{3})+$/.test(value)) {
    return Number(value.replace(/\./g, ""));
  }
  if (/^\d{1,3}(,\d{3})+(\.\d{1,2})?$/.test(value)) {
    return Number(value.replace(/,/g, ""));
  }
  if (/^\d+,\d{1,2}$/.test(value)) {
    return Number(value.replace(",", "."));
  }
  return Number(value.replace(/,/g, ""));
}

/**
 * Infer ISO currency from page text or price symbols.
 * @param {string} pageText
 * @param {string[]} priceTexts
 * @returns {string | null}
 */
export function parsePageCurrency(pageText, priceTexts = []) {
  const text = `${pageText}\n${priceTexts.join("\n")}`;
  const labeled = text.match(/\bCurrency\s*([A-Z]{3})\b/i);
  if (labeled) {
    return labeled[1].toUpperCase();
  }
  if (/R\$/.test(text)) return "BRL";
  if (/€/.test(text)) return "EUR";
  if (/£/.test(text)) return "GBP";
  if (/US\$|\$/.test(text)) return "USD";
  return null;
}

/**
 * Collapse calendar day rows to one entry per departure date.
 * @param {{ label: string, text: string }[]} rows
 * @returns {Map<string, { price: number | null, label: string }>}
 */
export function calendarDaysFromRows(rows) {
  /** @type {Map<string, { price: number | null, label: string }>} */
  const days = new Map();
  if (!Array.isArray(rows)) {
    return days;
  }
  for (const row of rows) {
    if (!row || typeof row !== "object") {
      continue;
    }
    const departureDate = parseCalendarDate(row.label);
    if (!departureDate) continue;
    const price = parseCalendarPrice(row.text);
    const existing = days.get(departureDate);
    if (!existing || (existing.price === null && price !== null)) {
      days.set(departureDate, { price, label: row.text });
    }
  }
  return days;
}

/**
 * Read priced calendar days from a stubbed or live calendar sample.
 * Dates with no price are omitted. Currency comes from the page text
 * (and day labels) rather than a hardcoded default.
 *
 * @param {{
 *   pageText?: string,
 *   calendarText?: string,
 *   days?: { label: string, text?: string }[],
 * }} sample
 * @param {{ fromDate?: string, toDate?: string }} [window]
 * @returns {{ currency: string, rawFares: { departureDate: string, price: number, currency: string }[] }}
 */
export function parseCalendarSample(sample, window = {}) {
  if (!sample || typeof sample !== "object") {
    throw new Error("Calendar sample must be an object");
  }
  const rows = Array.isArray(sample.days)
    ? sample.days.map((day) => ({
        label: String(day?.label ?? ""),
        text: String(day?.text ?? day?.label ?? ""),
      }))
    : [];
  const calendarText =
    typeof sample.calendarText === "string"
      ? sample.calendarText
      : rows.map((row) => row.text).join("\n");
  if (!calendarPricesLoaded(calendarText)) {
    throw new Error("Date calendar prices did not load");
  }

  const days = calendarDaysFromRows(rows);
  const pageText = typeof sample.pageText === "string" ? sample.pageText : "";
  const priceTexts = [...days.values()].map((day) => day.label);
  const currency = parsePageCurrency(pageText, priceTexts);
  if (!currency) {
    throw new Error("Could not read the currency shown on the page");
  }

  const rawFares = [];
  for (const [departureDate, day] of [...days.entries()].sort()) {
    if (window.fromDate && departureDate < window.fromDate) {
      continue;
    }
    if (window.toDate && departureDate > window.toDate) {
      continue;
    }
    if (day.price === null) {
      continue;
    }
    rawFares.push({ departureDate, price: day.price, currency });
  }

  if (rawFares.length === 0) {
    throw new Error("Date calendar returned no prices for the requested window");
  }

  return { currency, rawFares };
}

/**
 * @param {string} filePath
 */
export async function readCalendarSampleFile(filePath) {
  const { readFile } = await import("node:fs/promises");
  const payload = JSON.parse(await readFile(filePath, "utf8"));
  return parseCalendarSample(payload);
}
