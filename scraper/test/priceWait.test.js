import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  DEFAULT_PRICE_WAIT_MS,
  priceWaitMsForAttempt,
  priceWaitSeconds,
} from "../src/priceWait.js";

describe("priceWait", () => {
  it("keeps the current 20 second wait on attempt 1", () => {
    assert.equal(DEFAULT_PRICE_WAIT_MS, 20_000);
    assert.equal(priceWaitMsForAttempt(1), 20_000);
    assert.equal(priceWaitSeconds(priceWaitMsForAttempt(1)), 20);
  });

  it("waits longer on attempt 2 and longer still on attempt 3", () => {
    assert.equal(priceWaitMsForAttempt(2), 40_000);
    assert.equal(priceWaitMsForAttempt(3), 60_000);
    assert.ok(priceWaitMsForAttempt(2) > priceWaitMsForAttempt(1));
    assert.ok(priceWaitMsForAttempt(3) > priceWaitMsForAttempt(2));
  });
});
