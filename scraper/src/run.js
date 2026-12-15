import { parseFixtureFile } from "./fixtureParser.js";
import { buildSnapshot } from "./snapshot.js";
import { writeSnapshot } from "./writeSnapshot.js";

/**
 * Offline collect: parse HTML fixture → normalize → write incoming snapshot.
 *
 * @param {import('./args.js').ScraperConfig} config
 * @returns {Promise<{ snapshot: object, path: string }>}
 */
export async function runCollect(config) {
  const rawFares = await parseFixtureFile(config.fixturePath);
  const snapshot = buildSnapshot({ config, rawFares });
  const outPath = await writeSnapshot(snapshot, config.outDir);
  return { snapshot, path: outPath };
}
