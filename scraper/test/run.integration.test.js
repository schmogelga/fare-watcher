import assert from "node:assert/strict";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { describe, it } from "node:test";
import { runCollect } from "../src/run.js";

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), "..");
const fixturePath = path.join(root, "fixtures", "sample-results.html");
const liveSamplePath = path.join(root, "fixtures", "live-sample.json");

describe("runCollect integration", () => {
  it("writes schema-valid snapshot into incoming/ from fixture", async () => {
    const outDir = await mkdtemp(path.join(os.tmpdir(), "fw-incoming-"));
    try {
      const { path: outPath, snapshot } = await runCollect({
        origin: "POA",
        destination: "LIS",
        fromDate: "2027-09-01",
        toDate: "2027-10-31",
        mode: "fixture",
        fixturePath,
        outDir,
        source: "playwright-generic",
        currency: "BRL",
        tripType: "one_way",
        collectedAt: "2026-12-15T14:30:00Z",
      });

      assert.ok(outPath.startsWith(outDir));
      assert.match(path.basename(outPath), /^playwright-generic_POA-LIS_.*\.json$/);

      assert.equal(snapshot.schema_version, "1");
      assert.equal(snapshot.origin, "POA");
      assert.equal(snapshot.destination, "LIS");
      assert.equal(snapshot.trip_type, "one_way");
      assert.equal(snapshot.source, "playwright-generic");
      assert.equal(snapshot.currency, "BRL");
      assert.equal(snapshot.collected_at, "2026-12-15T14:30:00Z");
      assert.deepEqual(snapshot.fares, [
        { departure_date: "2027-09-10", price: 2890.5, currency: "BRL" },
        { departure_date: "2027-09-17", price: 3120, currency: "BRL" },
        { departure_date: "2027-10-01", price: 2750, currency: "BRL" },
      ]);

      const onDisk = JSON.parse(await readFile(outPath, "utf8"));
      assert.deepEqual(onDisk, snapshot);

      assert.equal(
        onDisk.fares.some((f) => f.departure_date === "2027-11-15"),
        false,
      );
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  });

  it("writes a live snapshot from a stubbed calendar sample", async () => {
    const outDir = await mkdtemp(path.join(os.tmpdir(), "fw-live-"));
    try {
      const { snapshot } = await runCollect(
        {
          origin: "POA",
          destination: "LIS",
          fromDate: "2027-09-01",
          toDate: "2027-10-31",
          mode: "live",
          fixturePath: null,
          outDir,
          source: "playwright-generic",
          currency: "BRL",
          tripType: "one_way",
          collectedAt: "2026-12-15T14:30:00Z",
        },
        { liveSamplePath },
      );

      assert.equal(snapshot.schema_version, "1");
      assert.equal(snapshot.origin, "POA");
      assert.equal(snapshot.destination, "LIS");
      assert.equal(snapshot.currency, "USD");
      assert.deepEqual(snapshot.fares, [
        { departure_date: "2027-09-10", price: 812, currency: "USD" },
        { departure_date: "2027-09-17", price: 790.5, currency: "USD" },
        { departure_date: "2027-10-01", price: 845, currency: "USD" },
      ]);
      assert.equal(
        snapshot.fares.some((f) => f.departure_date === "2027-09-11"),
        false,
      );
      const body = JSON.stringify(snapshot);
      assert.equal(body.includes("<"), false);
      assert.equal(/cookie/i.test(body), false);
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  });
});
