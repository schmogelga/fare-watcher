import assert from "node:assert/strict";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { describe, it } from "node:test";
import { parseFixtureFile, parseFixtureHtml } from "../src/fixtureParser.js";

const fixturesDir = path.join(path.dirname(fileURLToPath(import.meta.url)), "..", "fixtures");

describe("fixtureParser", () => {
  it("parses sample HTML fixture without network", async () => {
    const fares = await parseFixtureFile(path.join(fixturesDir, "sample-results.html"));
    assert.equal(fares.length, 5);
    assert.equal(fares[0].departureDate, "2027-09-10");
    assert.equal(fares[0].price, 3120);
    assert.equal(fares[1].price, 2890.5);
  });

  it("rejects fare-result missing price", () => {
    assert.throws(
      () => parseFixtureHtml('<div class="fare-result" data-departure-date="2027-09-10"></div>'),
      /missing data-departure-date or data-price/,
    );
  });
});
