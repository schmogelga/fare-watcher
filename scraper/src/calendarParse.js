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
 * Extract a non-negative major-unit price from visible calendar text.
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
  const match = compact.match(
    /(?:R\$|US\$|\$|€|£|¥)\s*([0-9]{1,3}(?:[.,][0-9]{3})*(?:[.,][0-9]{1,2})?|[0-9]+(?:[.,][0-9]{1,2})?)|([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?)/,
  );
  if (!match) {
    return null;
  }
  const raw = match[1] ?? match[2];
  if (!raw) {
    return null;
  }
  const normalized = normalizePriceNumber(raw);
  return Number.isFinite(normalized) ? normalized : null;
}

function normalizePriceNumber(raw) {
  const value = raw.trim();
  if (/^\d{1,3}(\.\d{3})+,\d{1,2}$/.test(value)) {
    return Number(value.replace(/\./g, "").replace(",", "."));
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
