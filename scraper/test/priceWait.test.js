import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  DEFAULT_PRICE_WAIT_MS,
  priceWaitMsForAttempt,
  priceWaitSeconds,
} from "../src/priceWait.js";

describe("priceWait", () => {
  it("waits 60 seconds on attempt 1 so delayed calendar prices can land", () => {
    assert.equal(DEFAULT_PRICE_WAIT_MS, 60_000);
    assert.equal(priceWaitMsForAttempt(1), 60_000);
    assert.equal(priceWaitSeconds(priceWaitMsForAttempt(1)), 60);
  });

  it("waits longer on attempt 2 and longer still on attempt 3", () => {
    assert.equal(priceWaitMsForAttempt(2), 90_000);
    assert.equal(priceWaitMsForAttempt(3), 120_000);
    assert.ok(priceWaitMsForAttempt(2) > priceWaitMsForAttempt(1));
    assert.ok(priceWaitMsForAttempt(3) > priceWaitMsForAttempt(2));
  });
});
