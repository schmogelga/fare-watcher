import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  parseCalendarDate,
  parseCalendarPrice,
  parsePageCurrency,
} from "../src/calendarParse.js";
import { parseLiveSample } from "../src/liveSample.js";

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
