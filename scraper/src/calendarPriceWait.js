import { calendarPricesLoaded } from "./calendarParse.js";

const MAX_DIALOG_TEXT_CHARS = 8000;

/**
 * Collapse calendar dialog text onto one line so Core can save it on the
 * Collect run error. Keep the wording the scraper actually read.
 *
 * @param {unknown} value
 * @returns {string}
 */
export function formatCalendarDialogText(value) {
  const text = String(value ?? "")
    .replace(/\s+/g, " ")
    .trim();
  if (!text) {
    return "(empty)";
  }
  if (text.length > MAX_DIALOG_TEXT_CHARS) {
    return `${text.slice(0, MAX_DIALOG_TEXT_CHARS - 1)}…`;
  }
  return text;
}

/**
 * Failure text for a calendar-price wait. Includes the last dialog innerText,
 * and textContent when that string differs.
 *
 * @param {unknown} innerText
 * @param {unknown} textContent
 * @returns {string}
 */
export function calendarPricesDidNotLoadMessage(innerText, textContent) {
  const inner = formatCalendarDialogText(innerText);
  const content = formatCalendarDialogText(textContent);
  let message = `Date calendar prices did not load. Dialog innerText: ${inner}`;
  if (content !== inner) {
    message += `. Dialog textContent: ${content}`;
  }
  return message;
}

/**
 * Wait until the open calendar dialog text matches calendarPricesLoaded.
 * The wait polls after the page and calendar have loaded, so a delayed
 * price render can still land. The wait still reads `innerText || textContent`.
 * On failure, the error records the last innerText, and textContent when it differs.
 *
 * @param {{ waitForTimeout: (ms: number) => Promise<unknown> }} page
 * @param {{ evaluate: (fn: (dialog: { innerText?: string, textContent?: string }) => unknown) => Promise<unknown> }} calendar
 * @param {number} priceWaitMs
 * @param {(page: unknown) => Promise<void>} assertNotBlocked
 */
export async function waitForCalendarPrices(page, calendar, priceWaitMs, assertNotBlocked) {
  const deadline = Date.now() + priceWaitMs;
  let lastInnerText = "";
  let lastTextContent = "";
  let readDialog = false;

  while (Date.now() < deadline) {
    const snapshot = await readCalendarDialog(calendar);
    lastInnerText = snapshot.innerText;
    lastTextContent = snapshot.textContent;
    readDialog = true;
    const text = snapshot.innerText || snapshot.textContent || "";
    if (calendarPricesLoaded(text)) {
      return;
    }
    await page.waitForTimeout(400);
  }

  if (!readDialog) {
    const snapshot = await readCalendarDialog(calendar);
    lastInnerText = snapshot.innerText;
    lastTextContent = snapshot.textContent;
  }

  await assertNotBlocked(page);
  throw new Error(calendarPricesDidNotLoadMessage(lastInnerText, lastTextContent));
}

/**
 * @param {{ evaluate: (fn: (dialog: { innerText?: string, textContent?: string }) => unknown) => Promise<unknown> }} calendar
 * @returns {Promise<{ innerText: string, textContent: string }>}
 */
async function readCalendarDialog(calendar) {
  const snapshot = await calendar.evaluate((dialog) => ({
    innerText: dialog.innerText || "",
    textContent: dialog.textContent || "",
  }));
  return {
    innerText: snapshot?.innerText ?? "",
    textContent: snapshot?.textContent ?? "",
  };
}
