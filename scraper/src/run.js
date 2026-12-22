import { parseFixtureFile } from "./fixtureParser.js";
import { collectLiveCalendar } from "./collectLive.js";
import { readLiveSampleFile } from "./liveSample.js";
import { buildSnapshot } from "./snapshot.js";
import { writeSnapshot } from "./writeSnapshot.js";

/**
 * Collect dispatch: --fixture reads local HTML; omitting --fixture selects live.
 *
 * @param {import('./args.js').ScraperConfig} config
 * @param {{ liveSamplePath?: string | null }} [options]
 * @returns {Promise<{ snapshot: object, path: string }>}
 */
export async function runCollect(config, options = {}) {
  let rawFares;
  let liveCurrency = null;

  if (config.mode === "live" || !config.fixturePath) {
    const samplePath = options.liveSamplePath ?? process.env.FARE_WATCHER_LIVE_SAMPLE ?? null;
    const live = samplePath
      ? await readLiveSampleFile(samplePath)
      : await collectLiveCalendar(config);
    rawFares = live.rawFares;
    liveCurrency = live.currency;
  } else {
    rawFares = await parseFixtureFile(config.fixturePath);
  }

  const snapshotConfig = liveCurrency
    ? { ...config, currency: liveCurrency }
    : config;
  const snapshot = buildSnapshot({ config: snapshotConfig, rawFares });
  const outPath = await writeSnapshot(snapshot, config.outDir);
  return { snapshot, path: outPath };
}
