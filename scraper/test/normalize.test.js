import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { normalizeFares } from "../src/normalize.js";

describe("normalizeFares", () => {
  it("keeps min price per departure_date and filters window", () => {
    const rows = normalizeFares(
      [
        { departureDate: "2027-09-10", price: 3120 },
        { departureDate: "2027-09-10", price: 2890.5 },
        { departureDate: "2027-09-17", price: 3120 },
        { departureDate: "2027-11-15", price: 1999 },
      ],
      { fromDate: "2027-09-01", toDate: "2027-10-31" },
    );
    assert.deepEqual(rows, [
      { departure_date: "2027-09-10", price: 2890.5 },
      { departure_date: "2027-09-17", price: 3120 },
    ]);
  });
});
