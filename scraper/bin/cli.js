#!/usr/bin/env node

import { createRequire } from "node:module";
import { parseArgs, printHelp } from "../src/args.js";
import { runCollect } from "../src/run.js";

const require = createRequire(import.meta.url);
const { version: VERSION } = require("../package.json");

async function main() {
  let parsed;
  try {
    parsed = parseArgs(process.argv.slice(2));
  } catch (err) {
    console.error(err.message);
    console.error();
    console.error(printHelp(VERSION));
    process.exit(1);
  }

  if (parsed.help) {
    console.log(printHelp(VERSION));
    process.exit(0);
  }
  if (parsed.version) {
    console.log(VERSION);
    process.exit(0);
  }

  try {
    const { path, snapshot } = await runCollect(parsed.config);
    console.log(`Wrote snapshot (${snapshot.fares.length} fares): ${path}`);
  } catch (err) {
    console.error(`Scrape failed: ${err.message}`);
    process.exit(1);
  }
}

main();
