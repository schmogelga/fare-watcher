import { parseFixtureFile } from "./fixtureParser.js";
import { collectLiveStub } from "./liveStub.js";
import { buildSnapshot } from "./snapshot.js";
import { writeSnapshot } from "./writeSnapshot.js";

/**
 * Collect dispatch: --fixture reads local HTML; omitting --fixture selects live.
 * L1 live path is a stub (no network, no browser, no calendar scrape).
 *
 * @param {import('./args.js').ScraperConfig} config
 * @returns {Promise<{ snapshot: object, path: string }>}
 */
export async function runCollect(config) {
  if (config.mode === "live" || !config.fixturePath) {
    await collectLiveStub(config);
  }

  const rawFares = await parseFixtureFile(config.fixturePath);
  const snapshot = buildSnapshot({ config, rawFares });
  const outPath = await writeSnapshot(snapshot, config.outDir);
  return { snapshot, path: outPath };
}
