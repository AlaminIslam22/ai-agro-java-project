# Phase 02 — Frontend Performance Optimization Findings

## Root Causes Addressed
1. **Render-blocking Tailwind Play CDN (`https://cdn.tailwindcss.com`)** — Replaced with build-time compiled Tailwind v3.4.17 CSS (`16.98 kB` gzip, immutable hashed asset).
2. **Oversized `index.html` inline Tailwind config** — Removed, shrinking `dist/index.html` from `8.35 kB` to `3.01 kB` (`-64%`).

## Route Loading & Bundle Audit
- All routes in `frontend/src/App.tsx` are already code-split with `React.lazy()` and `<Suspense>` wrapped in `DashboardLayout` and `PublicLayout`.
- `vendor-firebase-analytics` (`9.54 KB`) is already split from `vendor-firebase` (`497.70 KB`).
- JS total remained unchanged at `1957.79 KB` across 255 modules.

## Remaining Bottlenecks (Not Modified in Phase 02)
1. **`aerial-crop-field.webp` (`393.08 KB`)** — Largest single image asset in `dist/assets/`. Candidate for lower-resolution/quality re-encoding.
2. **`vendor-firebase` (`497.70 KB`)** — Largest JS chunk (standard Firebase Auth + Firestore SDK footprint).
3. **`IoTDeviceConnectionPanel` (`61.82 KB`) & `FieldDashboardOverviewPage` (`59.29 KB`)** — Largest route/feature chunks (already lazy-loaded).
4. **Live browser Core Web Vitals & request waterfall profiling** — Currently unavailable due to Browser QA subagent quota limit (`RESOURCE_EXHAUSTED` / `429`).

## Request & Fetcher Observation
No protected fetchers were modified. Earlier Phase 1 fixed duplicate `farmService.fetchMyFarms()` triggers in `FarmContext.tsx` by keying on `user?.uid`. Live network waterfall inspection remains pending manual Chrome DevTools or reset browser QA quota.
