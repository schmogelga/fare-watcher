import assert from "node:assert/strict";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { describe, it } from "node:test";
import {
  createScrapeLog,
  defaultLogFile,
  formatLogLine,
  sanitizeLogText,
} from "../src/scrapeLog.js";

const route = {
  origin: "POA",
  destination: "LIS",
  fromDate: "2027-09-10",
  toDate: "2027-09-12",
};

describe("scrapeLog", () => {
  it("defaults to data/logs/scraper.log", () => {
    assert.match(defaultLogFile().replaceAll("\\", "/"), /data\/logs\/scraper\.log$/);
  });

  it("formats one short line with route, dates, and step", () => {
    assert.equal(
      formatLogLine(route, "opened the page"),
      "POA-LIS 2027-09-10 2027-09-12 opened the page",
    );
  });

  it("keeps error text short and drops HTML, cookies, and credentials", () => {
    assert.equal(
      sanitizeLogText("Date calendar prices did not load"),
      "Date calendar prices did not load",
    );
    assert.equal(
      sanitizeLogText(
        "Date calendar prices did not load. Dialog innerText: August 2027 1 2 3",
      ),
      "Date calendar prices did not load. Dialog innerText: August 2027 1 2 3",
    );
    assert.equal(
      sanitizeLogText("<html>cookie=secret password=hunter2</html>\npage dump"),
      "unknown error",
    );
    assert.equal(
      sanitizeLogText("blocked cookie=abc123; token"),
      "blocked token",
    );
  });

  it("writes the same lines to the log file and the terminal", async () => {
    const dir = await mkdtemp(path.join(os.tmpdir(), "fw-log-"));
    const logFile = path.join(dir, "scraper.log");
    const printed = [];
    try {
      const log = createScrapeLog(
        { ...route, logFile },
        { print: (line) => printed.push(line) },
      );
      log.step("opened the page");
      log.step("selected one-way");
      log.step("filled origin and destination");
      log.step("opened the calendar");
      log.step("moved to the start date");
      log.step("prices did not appear");
      log.failure("prices did not appear", "Date calendar prices did not load");

      const body = await readFile(logFile, "utf8");
      assert.deepEqual(printed, body.trimEnd().split("\n"));
      assert.match(body, /opened the page/);
      assert.match(body, /selected one-way/);
      assert.match(body, /filled origin and destination/);
      assert.match(body, /opened the calendar/);
      assert.match(body, /moved to the start date/);
      assert.match(body, /prices did not appear/);
      assert.match(body, /last completed step: prices did not appear/);
      assert.match(body, /error: Date calendar prices did not load/);
      assert.equal(body.includes("<"), false);
      assert.equal(/cookie/i.test(body), false);
    } finally {
      await rm(dir, { recursive: true, force: true });
    }
  });

  it("logs kept days and currency on success", async () => {
    const dir = await mkdtemp(path.join(os.tmpdir(), "fw-log-"));
    const logFile = path.join(dir, "scraper.log");
    try {
      const log = createScrapeLog({ ...route, logFile }, { print: () => {} });
      log.success(3, "BRL");
      const body = await readFile(logFile, "utf8");
      assert.equal(body, "POA-LIS 2027-09-10 2027-09-12 kept 3 days currency BRL\n");

      const again = createScrapeLog({ ...route, logFile }, { print: () => {} });
      again.step("opened the page");
      const replaced = await readFile(logFile, "utf8");
      assert.equal(replaced, "POA-LIS 2027-09-10 2027-09-12 opened the page\n");
    } finally {
      await rm(dir, { recursive: true, force: true });
    }
  });
});
