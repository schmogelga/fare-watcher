import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const SCRAPER_ROOT = path.join(path.dirname(fileURLToPath(import.meta.url)), "..");
const MAX_ERROR_CHARS = 200;
const MAX_CALENDAR_PRICE_ERROR_CHARS = 16_200;

/**
 * Default live-collect log file: repo `data/logs/scraper.log`.
 *
 * @returns {string}
 */
export function defaultLogFile() {
  return path.join(SCRAPER_ROOT, "..", "data", "logs", "scraper.log");
}

/**
 * Keep log lines to route, dates, step, and a short error. Drop HTML, cookies,
 * credentials, and page dumps.
 *
 * @param {unknown} value
 * @returns {string}
 */
export function sanitizeLogText(value) {
  const raw = String(value ?? "").replace(/\r\n/g, "\n");
  const calendarPriceError = raw
    .replace(/\s+/g, " ")
    .trim()
    .startsWith("Date calendar prices did not load");
  let text = (calendarPriceError ? raw : raw.split("\n")[0])
    .replace(/<[^>]*>/g, " ")
    .replace(/\b(?:set-)?cookie\b\s*[:=]\s*\S+/gi, " ")
    .replace(/\b(?:password|passwd|credential|authorization|bearer)\b\s*[:=]?\s*\S+/gi, " ")
    .replace(/\s+/g, " ")
    .trim();
  const maxChars = calendarPriceError ? MAX_CALENDAR_PRICE_ERROR_CHARS : MAX_ERROR_CHARS;
  if (text.length > maxChars) {
    text = `${text.slice(0, maxChars - 1)}…`;
  }
  return text || "unknown error";
}

/**
 * @param {{ origin: string, destination: string, fromDate: string, toDate: string }} route
 * @param {string} step
 * @returns {string}
 */
export function formatLogLine(route, step) {
  return `${route.origin}-${route.destination} ${route.fromDate} ${route.toDate} ${sanitizeLogText(step)}`;
}

/**
 * Live-collect step logger. Writes the same short lines to the log file and stderr.
 *
 * @param {{ origin: string, destination: string, fromDate: string, toDate: string, logFile?: string | null }} config
 * @param {{ appendFile?: (file: string, line: string) => void, resetFile?: (file: string) => void, print?: (line: string) => void }} [io]
 */
export function createScrapeLog(config, io = {}) {
  const logFile = config.logFile || defaultLogFile();
  const appendFile =
    io.appendFile ??
    ((file, line) => {
      fs.mkdirSync(path.dirname(file), { recursive: true });
      fs.appendFileSync(file, `${line}\n`, "utf8");
    });
  const resetFile =
    io.resetFile ??
    ((file) => {
      fs.mkdirSync(path.dirname(file), { recursive: true });
      fs.writeFileSync(file, "", "utf8");
    });
  const print = io.print ?? ((line) => console.error(line));
  let started = false;

  function write(step) {
    const line = formatLogLine(config, step);
    try {
      if (!started) {
        resetFile(logFile);
        started = true;
      }
      appendFile(logFile, line);
    } catch {
      // Keep collect going; the terminal still has the line.
    }
    print(line);
    return line;
  }

  return {
    logFile,
    step(name) {
      return write(name);
    },
    success(dayCount, currency) {
      return write(`kept ${dayCount} days currency ${currency}`);
    },
    failure(lastCompletedStep, errorText) {
      write(`last completed step: ${lastCompletedStep}`);
      return write(`error: ${sanitizeLogText(errorText)}`);
    },
  };
}
