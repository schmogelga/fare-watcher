/** Current live calendar-price wait used on the first Collect attempt. */
export const DEFAULT_PRICE_WAIT_MS = 60_000;

/**
 * Calendar-price wait by Collect attempt. Attempt 1 waits 60 seconds so a
 * delayed calendar-price render can land. Later attempts wait longer inside
 * the scraper. Core still launches each process.
 *
 * @type {Readonly<Record<number, number>>}
 */
export const PRICE_WAIT_MS_BY_ATTEMPT = Object.freeze({
  1: 60_000,
  2: 90_000,
  3: 120_000,
});

/**
 * @param {number} attempt Collect attempt number (1, 2, or 3)
 * @returns {number} milliseconds to wait for calendar prices
 */
export function priceWaitMsForAttempt(attempt) {
  const waitMs = PRICE_WAIT_MS_BY_ATTEMPT[attempt];
  if (waitMs === undefined) {
    throw new Error(`Collect attempt must be 1, 2, or 3: ${attempt}`);
  }
  return waitMs;
}

/**
 * @param {number} waitMs
 * @returns {number} whole seconds for logs and CLI
 */
export function priceWaitSeconds(waitMs) {
  return Math.round(waitMs / 1000);
}
