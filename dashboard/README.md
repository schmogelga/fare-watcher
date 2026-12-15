# Fare Watcher — Dashboard (M5)

Vite + React + TypeScript UI for fare history: route + multi-date selection, Recharts lines, cheapest departure / best-buy highlights, and empty/API error states.

## Prerequisites

- Node.js 20+
- Core HTTP API on `127.0.0.1:8080` when loading live data (`cd ../core && ./gradlew run --args='serve'`)

## Scripts

```bash
npm install
npm run dev          # http://127.0.0.1:5173 — proxies /api → Core
npm run build
npm run test         # Vitest unit tests
npm run test:e2e     # Playwright (mocked Core API)
npm run test:all
```

## Calling Core

- Default: browser requests go to `/api/...`; Vite rewrites to `http://127.0.0.1:8080/...`.
- Override proxy target: `FARE_WATCHER_API_PROXY=http://127.0.0.1:8080 npm run dev`
- Call Core directly (no proxy): set `VITE_API_BASE_URL=http://127.0.0.1:8080` when building or running Vite.

History endpoint: `GET /v1/fares/history?origin=&destination=&departure_date=` (see [`../docs/openapi-v0.yaml`](../docs/openapi-v0.yaml)).
