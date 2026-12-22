import assert from "node:assert/strict";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { describe, it } from "node:test";
import {
  calendarPricesLoaded,
  parseCalendarDate,
  parseCalendarPrice,
  parseCalendarSample,
  parsePageCurrency,
  readCalendarSampleFile,
} from "../src/calendarParse.js";
import { parseLiveSample } from "../src/liveSample.js";
import { buildSnapshot } from "../src/snapshot.js";

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), "..");
const calendarSamplePath = path.join(root, "fixtures", "live-calendar-sample.json");

describe("calendarParse", () => {
  it("parses calendar day labels and prices", () => {
    assert.equal(
      parseCalendarDate("Friday, September 10, 2027"),
      "2027-09-10",
    );
    assert.equal(parseCalendarPrice("10 $607"), 607);
    assert.equal(parseCalendarPrice("10$607"), 607);
    assert.equal(parseCalendarPrice("R$ 2.890,50"), 2890.5);
    assert.equal(parsePageCurrency("Currency USD", ["$607"]), "USD");
    assert.equal(parsePageCurrency("CurrencyUSD", ["10$607"]), "USD");
  });

  it("reads bare grouped calendar prices such as 5.620", () => {
    assert.equal(parseCalendarPrice("5.620"), 5620);
    assert.equal(parseCalendarPrice("8.050"), 8050);
    assert.equal(parseCalendarPrice("10 5.620"), 5620);
    assert.equal(parseCalendarPrice("Friday, September 10, 2027 10 5.620"), 5620);
    assert.equal(parseCalendarPrice("5,620"), 5620);
    assert.equal(parseCalendarPrice("R$ 5.620"), 5620);
    assert.equal(calendarPricesLoaded("10 5.620\n12 8.050"), true);
    assert.equal(calendarPricesLoaded("Friday, September 10, 2027 10"), false);
  });

  it("takes currency from the page when day cells have no mark", () => {
    assert.equal(parsePageCurrency("Currency BRL", ["10 5.620"]), "BRL");
    assert.equal(parsePageCurrency("Search R$", ["Friday, September 10, 2027 5.620"]), "BRL");
    assert.equal(parsePageCurrency("Google Flights", ["10 5.620"]), null);
  });
});

describe("calendar sample", () => {
  it("stores one bare grouped price per date and omits empty days", async () => {
    const parsed = await readCalendarSampleFile(calendarSamplePath);
    assert.equal(parsed.currency, "BRL");
    assert.deepEqual(parsed.rawFares, [
      { departureDate: "2027-09-10", price: 5620, currency: "BRL" },
      { departureDate: "2027-09-12", price: 8050, currency: "BRL" },
      { departureDate: "2027-09-13", price: 5620, currency: "BRL" },
    ]);
    assert.equal(
      parsed.rawFares.some((fare) => fare.departureDate === "2027-09-11"),
      false,
    );

    const snapshot = buildSnapshot({
      config: {
        origin: "POA",
        destination: "LIS",
        fromDate: "2027-09-10",
        toDate: "2027-09-12",
        tripType: "one_way",
        source: "playwright-generic",
        currency: parsed.currency,
        collectedAt: "2026-12-15T14:30:00Z",
      },
      rawFares: parsed.rawFares,
    });
    assert.equal(snapshot.schema_version, "1");
    assert.equal(snapshot.currency, "BRL");
    assert.deepEqual(snapshot.fares, [
      { departure_date: "2027-09-10", price: 5620, currency: "BRL" },
      { departure_date: "2027-09-12", price: 8050, currency: "BRL" },
    ]);
  });

  it("does not invent a currency when the page shows none", () => {
    assert.throws(
      () =>
        parseCalendarSample({
          pageText: "One way",
          calendarText: "10 5.620",
          days: [
            {
              label: "Friday, September 10, 2027",
              text: "Friday, September 10, 2027 10 5.620",
            },
          ],
        }),
      /Could not read the currency shown on the page/,
    );
  });
});

describe("liveSample", () => {
  it("omits days with no price and keeps the sample currency", () => {
    const parsed = parseLiveSample({
      currency: "usd",
      days: [
        { departureDate: "2027-09-10", price: 812 },
        { departureDate: "2027-09-11" },
      ],
    });
    assert.equal(parsed.currency, "USD");
    assert.deepEqual(parsed.rawFares, [
      { departureDate: "2027-09-10", price: 812, currency: "USD" },
    ]);
  });
});
