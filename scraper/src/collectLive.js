import { chromium } from "playwright";
import {
  calendarDaysFromRows,
  parsePageCurrency,
} from "./calendarParse.js";
import { waitForCalendarPrices } from "./calendarPriceWait.js";
import { createScrapeLog } from "./scrapeLog.js";
import { DEFAULT_PRICE_WAIT_MS, priceWaitSeconds } from "./priceWait.js";

const SITE = "https://www.google.com/travel/flights?hl=en";
const LIVE_TIMEOUT_MS = 20_000;

/**
 * Live collect: read per-day prices from the Google Flights date calendar.
 *
 * @param {import('./args.js').ScraperConfig} config
 * @returns {Promise<{ currency: string, rawFares: import('./fixtureParser.js').RawFare[] }>}
 */
export async function collectLiveCalendar(config) {
  const log = createScrapeLog(config);
  let lastStep = "none";
  const mark = (step) => {
    log.step(step);
    lastStep = step;
  };
  const attempt = config.attempt ?? 1;
  const priceWaitMs = config.priceWaitMs ?? DEFAULT_PRICE_WAIT_MS;
  mark(`attempt ${attempt} calendar-price wait ${priceWaitSeconds(priceWaitMs)} seconds`);

  if (!config.origin || !config.destination) {
    const err = new Error("Live collect requires origin and destination");
    log.failure(lastStep, err.message);
    throw err;
  }

  let browser;
  try {
    browser = await chromium.launch({ headless: true });
    const context = await browser.newContext({
      locale: "en-US",
      viewport: { width: 1440, height: 1100 },
    });
    const page = await context.newPage();
    page.setDefaultTimeout(LIVE_TIMEOUT_MS);

    await page.goto(SITE, { waitUntil: "load" });
    await waitForSearchForm(page);
    await waitForPageLoaded(page);
    await assertNotBlocked(page);
    mark("opened the page");

    await selectOneWay(page);
    mark("selected one-way");

    await chooseAirport(page, "from", config.origin);
    await chooseAirport(page, "to", config.destination);
    mark("filled origin and destination");

    const calendar = await openDepartureCalendar(page);
    await waitForCalendarLoaded(page, calendar);
    mark("opened the calendar");

    await revealDate(page, calendar, config.fromDate);
    await selectDay(calendar, config.fromDate);
    mark("moved to the start date");

    try {
      await waitForCalendarPrices(page, calendar, priceWaitMs, assertNotBlocked);
      mark("prices appeared");
    } catch (err) {
      mark("prices did not appear");
      throw err;
    }

    const days = await readCalendarDays(calendar);
    await coverWindow(page, calendar, days, config, priceWaitMs);

    const pageText = await page.locator("body").innerText();
    const priceTexts = [...days.values()].map((day) => day.label);
    const currency = parsePageCurrency(pageText, priceTexts);
    if (!currency) {
      throw new Error("Could not read the currency shown on the page");
    }

    const rawFares = [];
    for (const [departureDate, day] of days) {
      if (departureDate < config.fromDate || departureDate > config.toDate) {
        continue;
      }
      if (day.price === null) {
        continue;
      }
      rawFares.push({ departureDate, price: day.price, currency });
    }

    if (rawFares.length === 0) {
      throw new Error("Date calendar returned no prices for the requested window");
    }

    log.success(rawFares.length, currency);
    return { currency, rawFares };
  } catch (err) {
    const message = err instanceof Error ? err.message : String(err);
    log.failure(lastStep, message);
    throw err;
  } finally {
    if (browser) {
      await browser.close();
    }
  }
}

async function waitForSearchForm(page) {
  const deadline = Date.now() + LIVE_TIMEOUT_MS;
  while (Date.now() < deadline) {
    await assertNotBlocked(page);
    if (await page.getByRole("combobox", { name: /Change ticket type/i }).count()) {
      return;
    }
    await page.waitForTimeout(200);
  }
  await assertNotBlocked(page);
  throw new Error("Live search form did not load");
}

async function waitForPageLoaded(page) {
  try {
    await page.waitForLoadState("load", { timeout: LIVE_TIMEOUT_MS });
  } catch {
    // The search form wait already proved the page is usable.
  }
  await page.waitForFunction(() => document.readyState === "complete", null, {
    timeout: LIVE_TIMEOUT_MS,
  });
}

async function assertNotBlocked(page) {
  const url = page.url();
  const title = await page.title();
  let body = "";
  try {
    body = await page.locator("body").innerText();
  } catch {
    body = "";
  }
  if (
    /\/sorry\//i.test(url) ||
    /unusual traffic/i.test(title) ||
    /unusual traffic/i.test(body)
  ) {
    throw new Error("Live site blocked the anonymous search");
  }
}

async function selectOneWay(page) {
  await page.getByRole("combobox", { name: /Change ticket type/i }).click();
  await page.getByRole("option", { name: /^One way$/i }).click();
}

async function chooseAirport(page, which, code) {
  const start = page
    .getByRole("combobox", { name: which === "from" ? /Where from/i : /Where to/i })
    .first();
  await start.click();
  const editor = await visibleExpandedCombobox(page);
  await editor.fill(code);
  const option = page.getByRole("option", { name: new RegExp(`\\(${code}\\)`) }).first();
  await option.waitFor({ state: "visible" });
  await option.click();
}

async function visibleExpandedCombobox(page) {
  const editors = page.locator('input[role="combobox"][aria-expanded="true"]');
  const deadline = Date.now() + LIVE_TIMEOUT_MS;
  while (Date.now() < deadline) {
    const count = await editors.count();
    for (let i = 0; i < count; i++) {
      const editor = editors.nth(i);
      const box = await editor.boundingBox();
      if (box && box.width > 10 && box.height > 10) {
        return editor;
      }
    }
    await page.waitForTimeout(100);
  }
  throw new Error("Airport field did not become editable");
}

async function openDepartureCalendar(page) {
  await page.getByRole("textbox", { name: /^Departure$/i }).click();
  const calendar = await visibleCalendar(page);
  await calendar.waitFor({ state: "visible" });
  return calendar;
}

async function waitForCalendarLoaded(page, calendar) {
  const deadline = Date.now() + LIVE_TIMEOUT_MS;
  while (Date.now() < deadline) {
    await assertNotBlocked(page);
    const dayCells = calendar.locator('[role="grid"] [role="button"], [role="gridcell"]');
    if ((await dayCells.count()) > 0) {
      await calendar.waitFor({ state: "visible" });
      return;
    }
    await page.waitForTimeout(200);
  }
  await assertNotBlocked(page);
  throw new Error("Date calendar did not load");
}

async function visibleCalendar(page) {
  const dialogs = page.locator('[role="dialog"]').filter({
    has: page.locator('[role="grid"]'),
  });
  const deadline = Date.now() + LIVE_TIMEOUT_MS;
  while (Date.now() < deadline) {
    const count = await dialogs.count();
    for (let i = count - 1; i >= 0; i--) {
      const dialog = dialogs.nth(i);
      if (await dialog.isVisible()) {
        return dialog;
      }
    }
    await page.waitForTimeout(100);
  }
  throw new Error("Date calendar did not open");
}

async function revealDate(page, calendar, isoDate) {
  const day = calendar.getByRole("button", { name: new RegExp(dateLabel(isoDate), "i") });
  if (await day.count()) {
    await day.first().scrollIntoViewIfNeeded();
    return;
  }
  for (let i = 0; i < 18; i++) {
    const moved = await goToNextMonth(page, calendar);
    if (!moved) {
      break;
    }
    if (await day.count()) {
      await day.first().scrollIntoViewIfNeeded();
      return;
    }
  }
  throw new Error(`Date calendar did not show ${isoDate}`);
}

async function selectDay(calendar, isoDate) {
  const day = calendar.getByRole("button", { name: new RegExp(dateLabel(isoDate), "i") });
  if (!(await day.count())) {
    throw new Error(`Date calendar did not show ${isoDate}`);
  }
  await day.first().click();
}

async function coverWindow(page, calendar, days, config, priceWaitMs) {
  for (let i = 0; i < 18; i++) {
    if (windowCovered(days, config.toDate)) {
      return;
    }
    const moved = await goToNextMonth(page, calendar);
    if (!moved) {
      return;
    }
    const nextDay = firstUnpricedWindowDay(days, config);
    if (nextDay) {
      await selectDay(calendar, nextDay);
    }
    await waitForCalendarPrices(page, calendar, priceWaitMs, assertNotBlocked);
    const nextDays = await readCalendarDays(calendar);
    for (const [date, day] of nextDays) {
      const existing = days.get(date);
      if (!existing || (existing.price === null && day.price !== null)) {
        days.set(date, day);
      }
    }
  }
}

function windowCovered(days, toDate) {
  const priced = [...days.entries()]
    .filter(([, day]) => day.price !== null)
    .map(([date]) => date)
    .sort();
  const last = priced[priced.length - 1];
  return Boolean(last && last >= toDate);
}

function firstUnpricedWindowDay(days, config) {
  for (const [date, day] of [...days.entries()].sort()) {
    if (date < config.fromDate || date > config.toDate) {
      continue;
    }
    if (day.price === null) {
      return date;
    }
  }
  return config.toDate;
}

async function goToNextMonth(page, calendar) {
  const next = calendar.getByRole("button", { name: /^Next$/i });
  if (!(await next.count())) {
    return false;
  }
  await next.first().click();
  await page.waitForTimeout(400);
  return true;
}

async function readCalendarDays(calendar) {
  const rows = await calendar.evaluate((dialog) =>
    [...dialog.querySelectorAll("[aria-label]")]
      .map((el) => {
        const label = el.getAttribute("aria-label") || "";
        const host = el.closest('[role="button"]') || el.closest('[role="gridcell"]') || el.parentElement || el;
        const hostText =
          host instanceof HTMLElement ? host.innerText || host.textContent || "" : host.textContent || "";
        const text = `${label} ${hostText}`;
        return { label, text };
      })
      .filter((row) => /20\d{2}/.test(row.label)),
  );

  return calendarDaysFromRows(rows);
}

function dateLabel(isoDate) {
  const [year, month, day] = isoDate.split("-").map(Number);
  const stamp = new Date(Date.UTC(year, month - 1, day));
  return stamp.toLocaleDateString("en-US", {
    month: "long",
    day: "numeric",
    year: "numeric",
    timeZone: "UTC",
  });
}
