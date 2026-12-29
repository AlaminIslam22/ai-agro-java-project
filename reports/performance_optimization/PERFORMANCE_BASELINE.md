# AgroAI — Performance Baseline Report

- **Date:** 2026-12-29
- **Repository:** `D:\agro-ai-java-project` (branch `main`, HEAD `56caf28`)
- **Build tool:** Vite `8.4.0` + TypeScript (`tsc -b && vite build`)
- **Browser:** Playwright Chromium (`D:\.playwright-browsers\chromium-1254\chrome-win64\chrome.exe`, headless)
- **Network:** Local `vite preview` on `http://127.0.0.1:4173` (unthrottled loopback; external Google Fonts and Tailwind CDN live)
- **Viewports:** Desktop `1440×900`, Mobile `390×844`

## Baseline Bundle Metrics (`pnpm --dir frontend run build`)

- **Build duration:** `1.23 s` (`253 modules transformed`)
- `index.html`: `7.91 kB` (`gzip: 1.70 kB`)
- `index-*.css`: `5.86 kB` (`gzip: 1.72 kB`)
- `index-*.js`: `115.82 kB` (`gzip: 27.91 kB`)
- `vendor-react-*.js`: `324.11 kB` (`gzip: 96.45 kB`)
- `vendor-firebase-*.js`: `519.03 kB` (`gzip: 157.05 kB`)
- `vendor-utils-*.js`: `57.37 kB` (`gzip: 21.27 kB`)
- `LandingPage-*.js`: `41.62 kB` (`gzip: 8.98 kB`)
- `DashboardPage-*.js`: `48.23 kB` (`gzip: 9.88 kB`)
- `FieldDashboardOverviewPage-*.js`: `60.71 kB` (`gzip: 11.39 kB`)
- `IoTDeviceConnectionPanel-*.js`: `64.38 kB` (`gzip: 17.31 kB`)

## Baseline Browser Measurements

| Scenario | DCL (ms) | Load (ms) | FCP (ms) | LCP (ms) | CLS | TBT (ms) | Long Tasks | Resources (JS) | Transfer (kB) | Console Errors | HTTP Errors |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Desktop Cold `/` | 759 | 761 | *not captured* | *not captured* | 0.0000 | 890 | 6 | 18 (11) | 548.4 | 0 | 0 |
| Desktop Warm `/` | 254 | 258 | *not captured* | *not captured* | 0.0000 | 746 | 10 | 23 (12) | 4.1 | 0 | 0 |
| Desktop Cold `/login` | 733 | 734 | 864 | 1532 | 0.0001 | 364 | 4 | 15 (9) | 701.8 | 0 | 0 |
| Mobile Cold `/` (`390×844`) | 812 | 813 | 964 | 1716 | 0.0000 | 529 | 4 | 18 (11) | 455.4 | 0 | 0 |

*Note: On the baseline run, `fcpMs`/`lcpMs` reported `0` on `coldHome`/`warmHome` because the paint observer was registered after initial paint flush on the first navigation; `coldLogin` and `coldMobile` captured real FCP/LCP values. The post-optimization run added a `performance.getEntriesByType('paint')` fallback.*

## Baseline Route Transitions (Public SPA Links)

| Target Route | Elapsed (ms) |
|---|---:|
| `/explore` | 322 |
| `/jobs` | 107 |
| `/about` | 172 |
| `/login` | 110 |
| `/register` | 253 |

## Identified Evidence-Backed Bottlenecks

1. **Render-blocking Google Fonts & Material Symbols CSS (`frontend/index.html`)** — Two synchronous `<link rel="stylesheet">` tags delayed initial paint waiting on external font CSS.
2. **Artificial 650 ms navigation progress bar (`RouteTransitionLoader.tsx`)** — Hardcoded 4-`setTimeout` sequence ran for 650 ms on every route change (including initial mount) and did not check `prefers-reduced-motion`.
3. **Layout-unmounting `<Suspense>` boundary (`App.tsx` / `DashboardLayout.tsx` / `PublicLayout.tsx`)** — Only a single top-level `<Suspense fallback={<PageSkeletonLoader />}>` existed around `<Routes>`, causing lazy route switches to replace the entire layout shell with a full-screen loader.
4. **No route-chunk prefetching** — Clicking sidebar/navbar links only started downloading the lazy JS chunk after click.
5. **Eager `firebase/analytics` import inside `vendor-firebase` (`firebase.ts` / `vite.config.ts`)** — Bundled `firebase/analytics` (`9.54 kB`) into the monolithic `519.03 kB` `vendor-firebase` chunk and called `isSupported()` eagerly at startup.
6. **Duplicate unread-notification polling on tab focus (`useNotifications.ts`)** — Focusing the tab immediately after mount or a poll triggered a redundant `GET` unread-count request with no cooldown.
7. **Known larger remaining bottlenecks (deferred to avoid regression risk):**
   - `https://cdn.tailwindcss.com` render-blocking runtime compiler script in `frontend/index.html` (migrating to build-time PostCSS Tailwind requires visual regression testing across every page).
   - Eager `firebase/firestore` import in `firebase.ts` (kept synchronous to preserve the exported `db` / `getFirestoreDb()` contract verified by `firebase.test.ts`).
