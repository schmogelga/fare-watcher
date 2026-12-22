import assert from "node:assert/strict";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { describe, it } from "node:test";
import { runCollect } from "../src/run.js";

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), "..");
const fixturePath = path.join(root, "fixtures", "sample-results.html");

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

      // November fare is outside the window.
      assert.equal(
        onDisk.fares.some((f) => f.departure_date === "2027-11-15"),
        false,
      );
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  });

  it("selects the live stub when fixturePath is omitted and writes nothing", async () => {
    const outDir = await mkdtemp(path.join(os.tmpdir(), "fw-incoming-"));
    try {
      await assert.rejects(
        () =>
          runCollect({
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
          }),
        /Live scrape is not implemented yet/,
      );
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  });
});
