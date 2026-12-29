# AgroAI — Regression Test Report

- **Date:** 2026-12-29
- **Branch:** `main` (HEAD `56caf28` + uncommitted performance edits)

## 1. Automated Unit Tests

| Command | Result | Details |
|---|---|---|
| `pnpm --dir frontend test` | **PASS** | `38/38` test files passed, `218/218` tests passed (`11.76 s`, exit code `0`) |
| New test: `src/utils/routePrefetch.test.ts` | **PASS** | `2/2` tests passed (ignores unknown paths; deduplicates repeated/query/hash prefetches) |
| `src/services/firebase.test.ts` | **PASS** | `6/6` tests passed (exports, `analyticsPromise`, mock-token dev guard) |
| `src/context/roleRouting.test.ts` | **PASS** | `4/4` tests passed |
| `src/pages/RegistrationRoleFlow.test.tsx` | **PASS** | `3/3` tests passed |
| `src/pages/AddFieldPage.test.tsx` | **PASS** | `3/3` tests passed |
| `src/pages/CrossFieldHistoryIsolation.test.tsx` | **PASS** | `6/6` tests passed |
| `src/pages/RiceAssignmentIsolation.test.tsx` | **PASS** | `4/4` tests passed |
| `src/components/monitoring/IoTDeviceConnectionPanel.test.tsx` | **PASS** | `3/3` tests passed |
| `src/components/monitoring/FieldDemoTelemetryPanel.test.tsx` | **PASS** | `2/2` tests passed |
| `src/components/monitoring/FieldHistoryDashboard.test.tsx` | **PASS** | `2/2` tests passed |

## 2. Production TypeScript & Vite Build

| Command | Result | Details |
|---|---|---|
| `pnpm --dir frontend run build` (`tsc -b && vite build`) | **PASS** | `0` TypeScript errors, `254` modules transformed, built in `823 ms` (exit code `0`) |

## 3. Browser Runtime & Navigation Verification (Playwright Chromium)

| Check | Result | Details |
|---|---|---|
| Desktop cold visit (`/`) | **PASS** | Content rendered, `0` console errors, `0` HTTP errors, `0` failed requests |
| Desktop warm visit (`/`) | **PASS** | Content rendered, `FCP 300 ms`, `LCP 300 ms`, `CLS 0.0000`, `0` console errors |
| Desktop cold visit (`/login`) | **PASS** | Content rendered, `LCP 1140 ms`, `CLS 0.0001`, `0` console errors |
| Mobile cold visit (`/` `390×844`) | **PASS** | Content rendered, `FCP 540 ms`, `CLS 0.0001`, `0` console errors |
| Public SPA navigation (`/explore`, `/jobs`, `/about`, `/login`, `/register`) | **PASS** | All 5 routes navigated cleanly without full-page reloads |

## 4. Not Tested in This Session (Reasons)

- **Backend Maven suite:** NOT TESTED — zero backend files were modified in this optimization pass.
- **Live authenticated browser flows (Firebase login → dashboard → farm/field switching → IoT telemetry → AI disease upload):** NOT TESTED in Chromium during this run because the Spring Boot backend was stopped by a server restart prior to this task and live credentials must not be fabricated.
- **Firestore rules emulator tests:** NOT TESTED — `firestore.rules` was not modified.
