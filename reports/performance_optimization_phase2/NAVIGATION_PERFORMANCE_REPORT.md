# AgroAI Phase 2 — Navigation Performance Report

- **Date:** 2026-12-29
- **Browser:** Playwright Chromium (`chromium-1254`, headless, `1440×900`)
- **Server:** Local `vite preview` (`http://127.0.0.1:4174`)
- **Command:** `node C:\Users\HP\.gemini\antigravity\brain\b6fc64d8-01c3-4972-8424-a92883521c09\scratch\perf_phase2_audit.mjs`

## Verified Navigation Matrix

| Flow / Check | Result | Measured Evidence |
|---|---|---|
| Cold first visit `/` | **VERIFIED** | `FCP: 1136 ms`, Google Fonts both `non-blocking` (`446–448 ms`), Tailwind CDN `blocking` (`221 ms`) |
| Warm reload `/` | **VERIFIED** | `806 ms` full reload settle |
| Homepage `/` → `/login` | **VERIFIED** | `171 ms` |
| Public layout persistence (`/explore` → `/jobs` → `/about` → `/login`) | **VERIFIED** | DOM marker `data-audit-marker="persisted"` on `<header>` remained intact across all 3 transitions (`headerPersisted: true`) |
| SPA transition timing (incl. 250 ms settle check) | **VERIFIED** | `/jobs`: `472 ms`, `/about`: `344 ms`, `/login`: `378 ms` *(includes `250 ms` wait for header persistence check)* |
| No full document reload during SPA nav | **VERIFIED** | `beforeNavDocs: 1`, `afterNavDocs: 1` |
| Progress bar does not get stuck | **VERIFIED** | `stuckLoader: false` after `400 ms` |
| Browser Back & Forward | **VERIFIED** | `backOk: true` (`/about`), `forwardOk: true` (`/login`) |
| Direct URL refresh on public route (`/explore`) | **VERIFIED** | `publicRefreshOk: true` (rendered non-empty body) |
| Direct URL access on protected routes (`/dashboard`, `/farmer/dashboard`) | **VERIFIED** | Both redirected cleanly to `/login` (`protectedRedirectOk: true`, `farmerRedirectOk: true`) |
| Route prefetching deduplication | **VERIFIED** | `routePrefetch.test.ts` (`2/2` passed); no runtime prefetch errors observed |

## Console & Network Findings

- **HTTP 4xx/5xx responses:** `0` (`httpErrorCount: 0`)
- **Console errors (`3`):** All three were `Failed to load resource: net::ERR_CONNECTION_REFUSED` caused solely by the stopped local Spring Boot backend (`http://localhost:8080/api/v1/public/farms` and public data fetches).
- **Zero JS runtime/chunk errors** were observed.
