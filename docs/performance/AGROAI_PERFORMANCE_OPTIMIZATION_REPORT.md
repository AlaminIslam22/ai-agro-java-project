# AgroAI Performance Audit & Optimization Report

## 1. Executive Summary
A targeted, zero-regression performance audit and optimization pass was performed on `D:\agro-ai-java-project` (branch `main`, HEAD `56caf28`). All protected fetchers and service contracts were left **100% untouched**. Four root React context providers (`FarmContext`, `ThemeContext`, `LanguageContext`, `AuthContext`) were optimized to eliminate unnecessary app-wide re-renders and a redundant `fetchMyFarms()` trigger when the `user` object reference updates.

- **Frontend unit tests:** **40/40 files, 227/227 tests PASS** (`18.50s`).
- **Frontend production build:** **PASS** (`tsc -b && vite build`, 255 modules, `1.24s`).
- **New dependencies installed:** **None**.

## 2. Initial Performance Condition & Root Causes
1. **Unmemoized Root Context Providers (`ThemeContext`, `LanguageContext`, `AuthContext`, `FarmContext`)**
   - Every root provider allocated new value objects and callback references on every render, propagating re-renders through the entire authenticated app tree.
   - `FarmContext.tsx` listed `[isAuthenticated, user]` in `refreshFarms`'s dependency array instead of `user?.uid`, causing redundant `farmService.fetchMyFarms()` API calls whenever the `user` object reference changed (e.g., after `refreshProfile()`).
2. **#1 Remaining Architectural Bottleneck — Render-Blocking Tailwind Play CDN (`frontend/index.html:39`)**
   - `frontend/index.html` loads `<script src="https://cdn.tailwindcss.com"></script>` synchronously in `<head>`.
   - `tailwindcss` is **not** installed in `frontend/package.json`. As a result, every visitor downloads and runs the runtime Tailwind compiler on the main thread during initial load and every DOM/route update.
   - **Not modified in this pass** because migrating to build-time Tailwind CSS requires adding new devDependencies (`tailwindcss` + `@tailwindcss/vite`), which requires explicit approval under project rules.
3. **Largest Static Assets & Chunks (Baseline)**
   - `vendor-firebase`: `497.70 KB` (already split from `vendor-firebase-analytics` which is `9.54 KB`).
   - `aerial-crop-field.webp`: `393.08 KB`.
   - `vendor-react`: `316.52 KB`.
   - `hero-agriculture.webp`: `142.08 KB`.
   - `paddy-harvest.webp`: `128.92 KB`.
   - `index`: `117.89 KB` raw (`29.07 KB` gzip after optimization).

## 3. Backend, AI Service & Firebase Audit
- **Spring Boot (`backend/src/main/resources/application.yml` & `application-prod.yml`):**
  - Java 21 virtual threads **already enabled** (`spring.threads.virtual.enabled: true`).
  - HTTP response compression (gzip) **already enabled** for JSON/JS/CSS/SVG (`min-response-size: 1024`).
  - Entity/unread caches **already enabled** (`agroai.cache.enabled: true`, 30s/15s TTL, max 2000).
  - Production profile strictly locks `data-mode: PRODUCTION` and `allow-mock-tokens: false`.
  - Earlier verified Firestore composite indexes: **26/26 READY** (`GET /api/v1/public/farms` → HTTP `200`).
- **FastAPI (`ai-service/app/main.py`):**
  - Disease and tabular models **already warm up once at startup** inside FastAPI `lifespan` (no cold-start reloading per request).
  - Request ID middleware and thread-safe executor shutdown are properly configured.

## 4. Files Changed
| File | Optimization | Behavior Preserved |
|---|---|---|
| `frontend/src/context/FarmContext.tsx` | Depend on `user?.uid` instead of `user` object; memoize `activeFarm`, callbacks, and provider value | Identical farm CRUD, localStorage active farm restoration, and error semantics |
| `frontend/src/context/ThemeContext.tsx` | Memoize `setTheme`, `toggleTheme`, and provider value; extract `applyThemeToDocument` | Identical light/dark class & system preference behavior |
| `frontend/src/context/LanguageContext.tsx` | Memoize `setLanguage`, `toggleLanguage`, `t`, `formatNumber`, and provider value | Identical EN/BN translation & numeral formatting behavior |
| `frontend/src/context/AuthContext.tsx` | Memoize `refreshProfile`, `sendVerificationEmail`, `logout`, `mockLogin`, and provider value | Identical Firebase Auth, token refresh, `agroai:unauthorized`, and dev-only mock rules |

## 5. Protected Files Left Intentionally Unchanged
- `frontend/src/services/apiClient.ts`
- `frontend/src/services/monitoringService.ts`
- `frontend/src/services/farmService.ts`
- `frontend/src/services/fieldService.ts`
- `frontend/src/services/firebase.ts`
- All other files under `frontend/src/services/`
- All backend controllers/services and AI model artifacts/preprocessing

## 6. Before / After Measurements
| Metric | Baseline | After | Delta |
|---|---|---|---|
| JS Total (`dist`) | `1957.11 KB` | `1957.79 KB` | `+0.68 KB` (memo wrappers only) |
| CSS Total (`dist`) | `7.38 KB` | `7.38 KB` | `0 KB` |
| Image Total (`dist`) | `771.02 KB` | `771.02 KB` | `0 KB` |
| Modules transformed | `255` | `255` | `0` |
| Build time (`tsc -b && vite build`) | — | `1.24s` | PASS |
| Lighthouse / LCP / INP / CLS / FCP / TBT | `unavailable` | `unavailable` | Browser QA subagent quota error (`429`) |

JSON artifacts:
- `docs/performance/AGROAI_PERFORMANCE_BASELINE.json`
- `docs/performance/AGROAI_PERFORMANCE_AFTER.json`

## 7. Regression Verification
- **Frontend unit tests:** `40/40` test files, `227/227` tests **PASS** (`18.50s`).
- **Frontend build:** `tsc -b && vite build` **PASS** (`255` modules, `1.24s`).
- **Backend / AI service:** Untouched in this pass (previous verified results: AI hybrid `9/9 PASS`, Backend disease/research `12/12 PASS`).
- **Live browser Core Web Vitals:** **Unavailable / NOT TESTED** due to browser subagent quota limit (`RESOURCE_EXHAUSTED` / `429`).

## 8. Highest-Impact Next Step (Requires Approval)
1. **Replace Tailwind Play CDN (`https://cdn.tailwindcss.com`) with build-time Tailwind CSS** (`tailwindcss` + `@tailwindcss/vite` devDependencies). This is the single largest remaining frontend startup/TBT bottleneck because it removes the synchronous third-party runtime CSS compiler from `<head>` and eliminates runtime DOM style compilation during navigation.
2. **Re-compress `aerial-crop-field.webp` (`393 KB`)** to lower resolution/quality for the landing page hero if desired.
3. **Run live Lighthouse / Core Web Vitals trace** once browser automation quota resets or directly in Chrome DevTools against the production preview (`pnpm --dir frontend run preview`).

## 9. Readiness Assessment
- Safe root-context memoization and duplicate-farm-fetch fix: **COMPLETE & VERIFIED** via automated tests and production build.
- Build-time Tailwind migration & live browser CWV benchmarking: **PENDING** (awaiting dependency approval and browser trace availability).
- Git safety: Branch `main`, HEAD `56caf28`, all existing uncommitted changes preserved, no commits/pushes/deployments performed.
