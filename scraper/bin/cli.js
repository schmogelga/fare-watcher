#!/usr/bin/env node

const VERSION = "0.0.1";

const args = process.argv.slice(2);

if (args.includes("--version") || args.includes("-V")) {
  console.log(VERSION);
  process.exit(0);
}

if (args.includes("--help") || args.includes("-h") || args.length === 0) {
  printHelp();
  process.exit(0);
}

console.error(`Unknown option: ${args.join(" ")}`);
printHelp();
process.exit(1);

function printHelp() {
  console.log(`fare-watcher-scraper ${VERSION}

Usage:
  fare-watcher-scraper [options]

Options:
  -h, --help     Show this help and exit
  -V, --version  Print version and exit

M0 skeleton only — no live scrape yet.
Snapshots will write under data/snapshots/incoming/ in later slices.
`);
}
