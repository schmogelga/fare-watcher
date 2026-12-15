import { mkdir, writeFile } from "node:fs/promises";
import path from "node:path";
import { snapshotFileName } from "./snapshot.js";

/**
 * Write a schema v1 snapshot JSON into the incoming directory.
 *
 * @param {object} snapshot
 * @param {string} outDir
 * @returns {Promise<string>} absolute path written
 */
export async function writeSnapshot(snapshot, outDir) {
  const dir = path.resolve(outDir);
  await mkdir(dir, { recursive: true });
  const filePath = path.join(dir, snapshotFileName(snapshot));
  const body = `${JSON.stringify(snapshot, null, 2)}\n`;
  await writeFile(filePath, body, "utf8");
  return filePath;
}
