# Phase 03 — JavaScript Bundle Audit

## Initial Git State
- **Branch:** `main`
- **HEAD:** `56caf28`
- **Pre-existing uncommitted changes:** Preserved untouched (Phase 1–8D + Phase 1 context memoization + Phase 2 Tailwind v3.4.17 build-time migration).

## Emitted JavaScript Bundle Composition (106 Chunks)
- **Total emitted JS:** `1957.79 KB` raw across `106` chunks.
- **Largest chunks:**
  1. `vendor-firebase-DUluttBw.js` — `497.70 KB` (`153.98 kB` gzip)
  2. `vendor-react-BqDjSIIx.js` — `316.52 KB` (`96.45 kB` gzip)
  3. `index-Cx2u73DR.js` — `118.57 KB` (`29.09 kB` gzip)
  4. `IoTDeviceConnectionPanel-BIb_A5Q1.js` — `61.82 KB` (`17.35 kB` gzip)
  5. `FieldDashboardOverviewPage-whm6In3W.js` — `59.29 KB` (`11.40 kB` gzip)
  6. `vendor-utils-COOgfA9d.js` — `56.03 KB` (`21.27 kB` gzip)
  7. `DashboardPage-BbQvkqnD.js` — `47.11 KB` (`9.88 kB` gzip)
  8. `FarmerFieldDetailsPage-CfN9J1BF.js` — `44.78 KB` (`11.19 kB` gzip)
  9. `LandingPage-DEutPQmi.js` — `40.84 KB` (`9.02 kB` gzip)
  10. `FieldDetailsPage-BakhTy3f.js` — `35.97 KB` (`8.15 kB` gzip)

## Eager Imports & Initial Entry Analysis
`dist/index.html` preloads only the required core runtime:
- `rolldown-runtime`
- `vendor-react`
- `vendor-firebase` (`vendor-firebase-analytics` is already split into a separate `9.54 KB` lazy chunk)
- `firebase`
- `vendor-utils`
- `apiClient`
- `index` (includes `translations.ts` `40.73 KB` source and `DashboardLayout.tsx` `27.86 KB` source)

## Key Bottleneck Findings
- Zero unused heavy charting/date/UI libraries are installed (`package.json` runtime dependencies are only `react`, `react-dom`, `react-router-dom`, `axios`, `firebase`, `@lottiefiles/dotlottie-react`).
- `@lottiefiles/dotlottie-react` is already **lazy-loaded** inside `AgricultureLoader.tsx` and NOT bundled into the initial entry chunk.
- `translations.ts` (`40.73 KB` source) is intentionally kept eager because `translations.test.ts` imports it synchronously and EN/BN switching stays instantaneous.
- Protected services (`frontend/src/services/*`) were **not modified**.
