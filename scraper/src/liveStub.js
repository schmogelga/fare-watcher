/**
 * L1 live-path stub. Selects live collect without launching a browser or
 * performing the calendar scrape (that lands in L2).
 *
 * @param {import('./args.js').ScraperConfig} config
 * @returns {Promise<never>}
 */
export async function collectLiveStub(config) {
  if (!config.origin || !config.destination) {
    throw new Error("Live collect requires origin and destination");
  }
  throw new Error(
    "Live scrape is not implemented yet. Pass --fixture for the offline HTML path.",
  );
}
