import assert from "node:assert/strict";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { describe, it } from "node:test";
import {
  calendarPricesDidNotLoadMessage,
  waitForCalendarPrices,
} from "../src/calendarPriceWait.js";
import { createScrapeLog } from "../src/scrapeLog.js";

const route = {
  origin: "POA",
  destination: "OPO",
  fromDate: "2027-08-01",
  toDate: "2027-10-31",
};

function fakePage() {
  return {
    waitForTimeout: async () => {},
    url: () => "https://www.google.com/travel/flights?hl=en",
    title: async () => "Google Flights",
    locator: () => ({ innerText: async () => "Flights" }),
  };
}

function fakeCalendar(innerText, textContent = innerText) {
  return {
    evaluate: async (fn) => fn({ innerText, textContent }),
  };
}

async function assertNotBlocked() {}

describe("calendar price wait", () => {
  it("returns when the waited dialog text already has a grouped price", async () => {
    await waitForCalendarPrices(
      fakePage(),
      fakeCalendar("Friday, August 1, 2027 1 3.180"),
      50,
      assertNotBlocked,
    );
  });

  it("returns when a delayed price render lands after the calendar has loaded", async () => {
    let reads = 0;
    const calendar = {
      evaluate: async (fn) => {
        reads += 1;
        const innerText =
          reads < 3 ? "Friday, August 1, 2027 1 2 3" : "Friday, August 1, 2027 1 2 3 3.180";
        return fn({ innerText, textContent: innerText });
      },
    };
    await waitForCalendarPrices(fakePage(), calendar, 50, assertNotBlocked);
    assert.ok(reads >= 3);
  });

  it("includes the last dialog innerText when prices never appear", async () => {
    const innerText = "Friday, August 1, 2027\n1\n2\n3";
    await assert.rejects(
      () =>
        waitForCalendarPrices(
          fakePage(),
          fakeCalendar(innerText),
          20,
          assertNotBlocked,
        ),
      (err) => {
        assert.equal(err instanceof Error, true);
        assert.match(err.message, /^Date calendar prices did not load\./);
        assert.match(err.message, /Dialog innerText: Friday, August 1, 2027 1 2 3/);
        assert.equal(err.message.includes("Dialog textContent:"), false);
        return true;
      },
    );
  });

  it("includes textContent when it differs from innerText", async () => {
    const innerText = "Friday, August 1, 2027 1";
    const textContent = "Friday, August 1, 2027 1 3.180";
    await assert.rejects(
      () =>
        waitForCalendarPrices(
          fakePage(),
          fakeCalendar(innerText, textContent),
          20,
          assertNotBlocked,
        ),
      (err) => {
        assert.equal(
          err.message,
          calendarPricesDidNotLoadMessage(innerText, textContent),
        );
        assert.match(err.message, /Dialog innerText: Friday, August 1, 2027 1/);
        assert.match(err.message, /Dialog textContent: Friday, August 1, 2027 1 3\.180/);
        return true;
      },
    );
  });

  it("writes that dialog text on the scraper failure log", async () => {
    const dir = await mkdtemp(path.join(os.tmpdir(), "fw-price-wait-"));
    const logFile = path.join(dir, "scraper.log");
    try {
      const log = createScrapeLog({ ...route, logFile }, { print: () => {} });
      log.step("moved to the start date");
      log.step("prices did not appear");
      try {
        await waitForCalendarPrices(
          fakePage(),
          fakeCalendar("August 2027 1 2 3"),
          20,
          assertNotBlocked,
        );
        assert.fail("expected the price wait to fail");
      } catch (err) {
        log.failure("prices did not appear", err.message);
      }

      const body = await readFile(logFile, "utf8");
      assert.match(body, /moved to the start date/);
      assert.match(body, /prices did not appear/);
      assert.match(body, /last completed step: prices did not appear/);
      assert.match(
        body,
        /error: Date calendar prices did not load\. Dialog innerText: August 2027 1 2 3/,
      );
    } finally {
      await rm(dir, { recursive: true, force: true });
    }
  });
});
