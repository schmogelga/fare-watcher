import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { access, mkdtemp, readdir, rm } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { describe, it } from "node:test";

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), "..");
const cli = path.join(root, "bin", "cli.js");
const fixturePath = path.join(root, "fixtures", "sample-results.html");

function runCli(args, extraEnv = {}) {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, [cli, ...args], {
      cwd: root,
      env: { ...process.env, ...extraEnv },
      stdio: ["ignore", "pipe", "pipe"],
    });
    let stdout = "";
    let stderr = "";
    child.stdout.on("data", (chunk) => {
      stdout += chunk;
    });
    child.stderr.on("data", (chunk) => {
      stderr += chunk;
    });
    child.on("error", reject);
    child.on("close", (code) => {
      resolve({ code, stdout, stderr });
    });
  });
}

describe("CLI live or fixture", () => {
  it("writes a schema v1 snapshot from --fixture with no network", async () => {
    const outDir = await mkdtemp(path.join(os.tmpdir(), "fw-cli-"));
    try {
      const result = await runCli([
        "--origin",
        "POA",
        "--destination",
        "LIS",
        "--from-date",
        "2027-09-01",
        "--to-date",
        "2027-10-31",
        "--fixture",
        fixturePath,
        "--out-dir",
        outDir,
        "--collected-at",
        "2026-12-15T14:30:00Z",
      ]);
      assert.equal(result.code, 0, result.stderr);
      assert.match(result.stdout, /^Wrote snapshot \(3 fares\): /m);
      assert.equal(result.stderr.includes("opened the page"), false);
      const files = await readdir(outDir);
      assert.equal(files.length, 1);
      await assert.rejects(access(path.join(outDir, "scraper.log")));
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  });

  it("selects the live path when --fixture is omitted", async () => {
    const outDir = await mkdtemp(path.join(os.tmpdir(), "fw-cli-"));
    try {
      const result = await runCli(
        [
          "--origin",
          "POA",
          "--destination",
          "LIS",
          "--from-date",
          "2027-09-01",
          "--to-date",
          "2027-10-31",
          "--out-dir",
          outDir,
          "--collected-at",
          "2026-12-15T14:30:00Z",
        ],
        { FARE_WATCHER_LIVE_SAMPLE: path.join(root, "fixtures", "live-sample.json") },
      );
      assert.equal(result.code, 0, result.stderr);
      assert.match(result.stdout, /^Wrote snapshot \(3 fares\): /m);
      assert.equal(result.stderr.includes("opened the page"), false);
      const files = await readdir(outDir);
      assert.equal(files.length, 1);
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  });

  it("exits non-zero on live failure and writes no snapshot", async () => {
    const outDir = await mkdtemp(path.join(os.tmpdir(), "fw-cli-"));
    const logFile = path.join(outDir, "scraper.log");
    try {
      const result = await runCli(
        [
          "--origin",
          "POA",
          "--destination",
          "LIS",
          "--from-date",
          "2027-09-01",
          "--to-date",
          "2027-10-31",
          "--out-dir",
          outDir,
          "--log-file",
          logFile,
        ],
        { FARE_WATCHER_LIVE_SAMPLE: path.join(root, "fixtures", "missing-live-sample.json") },
      );
      assert.equal(result.code, 1);
      assert.match(result.stderr, /Scrape failed:/);
      assert.equal(result.stderr.includes("opened the page"), false);
      const files = await readdir(outDir);
      assert.equal(files.filter((name) => name.endsWith(".json")).length, 0);
      await assert.rejects(access(logFile));
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  });
});
