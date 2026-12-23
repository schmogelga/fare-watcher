import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { parseArgs } from "../src/args.js";

describe("parseArgs", () => {
  it("parses required route and date window", () => {
    const { config } = parseArgs([
      "--origin",
      "poa",
      "--destination",
      "lis",
      "--from-date",
      "2027-09-01",
      "--to-date",
      "2027-10-31",
      "--out-dir",
      "/tmp/incoming",
      "--fixture",
      "/tmp/f.html",
    ]);
    assert.equal(config.origin, "POA");
    assert.equal(config.destination, "LIS");
    assert.equal(config.fromDate, "2027-09-01");
    assert.equal(config.toDate, "2027-10-31");
    assert.equal(config.outDir, "/tmp/incoming");
    assert.equal(config.source, "playwright-generic");
    assert.equal(config.mode, "fixture");
    assert.equal(config.fixturePath, "/tmp/f.html");
  });

  it("selects the live path when --fixture is omitted", () => {
    const { config } = parseArgs([
      "--origin",
      "POA",
      "--destination",
      "LIS",
      "--from-date",
      "2027-09-01",
      "--to-date",
      "2027-10-31",
    ]);
    assert.equal(config.mode, "live");
    assert.equal(config.fixturePath, null);
    assert.equal(config.origin, "POA");
    assert.equal(config.destination, "LIS");
    assert.match(config.logFile.replaceAll("\\", "/"), /data\/logs\/scraper\.log$/);
    assert.equal(config.attempt, 1);
    assert.equal(config.priceWaitMs, 60_000);
  });

  it("maps later --attempt values to longer calendar-price waits", () => {
    const second = parseArgs([
      "--origin",
      "POA",
      "--destination",
      "LIS",
      "--from-date",
      "2027-09-01",
      "--to-date",
      "2027-10-31",
      "--attempt",
      "2",
    ]).config;
    const third = parseArgs([
      "--origin",
      "POA",
      "--destination",
      "LIS",
      "--from-date",
      "2027-09-01",
      "--to-date",
      "2027-10-31",
      "--attempt",
      "3",
    ]).config;
    assert.equal(second.attempt, 2);
    assert.equal(second.priceWaitMs, 90_000);
    assert.equal(third.attempt, 3);
    assert.equal(third.priceWaitMs, 120_000);
  });

  it("rejects an attempt outside 1, 2, or 3", () => {
    assert.throws(
      () =>
        parseArgs([
          "--origin",
          "POA",
          "--destination",
          "LIS",
          "--from-date",
          "2027-09-01",
          "--to-date",
          "2027-10-31",
          "--attempt",
          "4",
        ]),
      /--attempt must be 1, 2, or 3/,
    );
  });

  it("accepts --log-file for the live step log", () => {
    const { config } = parseArgs([
      "--origin",
      "POA",
      "--destination",
      "LIS",
      "--from-date",
      "2027-09-01",
      "--to-date",
      "2027-10-31",
      "--log-file",
      "/tmp/fw-scraper.log",
    ]);
    assert.equal(config.logFile, "/tmp/fw-scraper.log");
  });

  it("rejects inverted date window", () => {
    assert.throws(
      () =>
        parseArgs([
          "--origin",
          "POA",
          "--destination",
          "LIS",
          "--from-date",
          "2027-11-01",
          "--to-date",
          "2027-10-01",
        ]),
      /from-date must be on or before/,
    );
  });

  it("rejects missing origin", () => {
    assert.throws(
      () =>
        parseArgs([
          "--destination",
          "LIS",
          "--from-date",
          "2027-09-01",
          "--to-date",
          "2027-10-31",
        ]),
      /Missing required option: --origin/,
    );
  });

  it("returns help / version flags", () => {
    assert.deepEqual(parseArgs(["--help"]), { help: true });
    assert.deepEqual(parseArgs(["-V"]), { version: true });
  });
});
