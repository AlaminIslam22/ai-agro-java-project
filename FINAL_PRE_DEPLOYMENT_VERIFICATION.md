# AgroAI — Final Pre-Deployment Verification

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Branch / Base Commit:** `main...origin/main` at `5299ac7`  
**Git Actions Performed:** **None** (no commit, no push, no deploy, no production configuration change)

---

## Decision: **CONDITIONAL NO-GO** (Ready for Staging / **NO-GO** for Blind Production Release)

All **local** code, automated test suites, production frontend build, and Firestore Emulator security rules tests (**31/31**) pass. However, a direct production release is **NO-GO** until the staging/production prerequisites in Section 6 (environment variables, `firestore.rules` deployment, CORS, secret rotation check, and live smoke tests) are executed and verified.

---

## 1. Git Safety Audit

- **Branch:** `main...origin/main` (`5299ac7`).
- **Existing modifications preserved:** All **39 tracked modified files** and untracked new files (`AUDIT_AND_FIX_PLAN.md`, `BUG_FIX_REPORT.md`, `PERFORMANCE_OPTIMIZATION_REPORT.md`, `TEST_RESULTS_REPORT.md`, `DEPLOYMENT_CHECKLIST.md`, `docs/PERFORMANCE_OPTIMIZATION_PLAN.md`, `reports/`, `ai-service/tests/test_disease_validation.py`, `CacheConfig.java`, `ConcurrentIo.java`, `ScopedTtlCache.java`, `backend/src/test/java/com/agroai/perf/`, and 4 `.webp` images) are intact.
- **Unrelated user changes:** None found outside the bug-fix, Java 21 concurrency, security, WebP, and QA report scope.
- **Protected frontend fetchers:** Only `frontend/src/services/apiClient.ts` has a minimal 1-line guard (`import.meta.env.DEV ? 'http://localhost:8080/api/v1' : ''`) preventing silent `localhost:8080` fallback in production builds. No other protected fetcher files were modified.
- **Added in this verification pass:** `[RULE-31]` test case in `frontend/src/rules/firestore.rules.test.ts` to explicitly exercise `MANAGER`, `OBSERVER`, and revoked `MANAGER` access against the updated `firestore.rules`.

---

## 2. Firestore Security Rules Verification (Local Emulator)

- **Inspected file:** [firestore.rules](file:///d:/agro-ai-java-project/firestore.rules)
  - `isFarmManager(farmId)` requires `hasSafeUid()`, an `ACTIVE` membership document, and `role in ['OWNER', 'MANAGER']`.
  - Read rules for `applications`, `application_history`, and `application_messages` restrict access to `resource.data.applicantUid == request.auth.uid || isFarmManager(resource.data.farmId)`.
  - All client writes (`allow write: if false`) remain denied across backend-managed collections.
- **Command executed:**
  ```powershell
  firebase emulators:exec --only firestore --project demo-agroai "pnpm --dir frontend run test:rules"
  ```
- **Exact result:** **PASS** — exit code `0`, `Test Files: 1 passed (1)`, `Tests: 31 passed (31)`, duration `13.89s`.
- **Role access matrix verified in emulator:**

| Principal | `applications` | `application_history` | `application_messages` | Test(s) |
|---|---|---|---|---|
| Applicant (`CHARLIE_FARMER_UID`) | ALLOWED | ALLOWED | ALLOWED | `[RULE-18]`, `[RULE-19]` |
| Active `OWNER` (`ALICE_UID`) | ALLOWED | ALLOWED | ALLOWED | `[RULE-18]`, `[RULE-19]` |
| Active `MANAGER` (`MANAGER_UID`) | ALLOWED | ALLOWED | ALLOWED | `[RULE-31]` |
| Active `OBSERVER` (`OBSERVER_UID`) | **DENIED** | **DENIED** | **DENIED** | `[RULE-31]` |
| Revoked `MANAGER` (`BOB_UID`) | **DENIED** | **DENIED** | **DENIED** | `[RULE-31]` |
| Unauthorized stranger (`stranger-999`) | **DENIED** | **DENIED** | **DENIED** | `[RULE-18]`, `[RULE-19]` |

- **Production deployment status:** **NOT DEPLOYED.** Run `firebase deploy --only firestore:rules` only after explicit authorization.

---

## 3. Vercel Configuration & Frontend Build Verification

- **Inspected:** [frontend/vercel.json](file:///d:/agro-ai-java-project/frontend/vercel.json), [frontend/src/services/apiClient.ts](file:///d:/agro-ai-java-project/frontend/src/services/apiClient.ts), [frontend/.env.example](file:///d:/agro-ai-java-project/frontend/.env.example), [frontend/vite.config.ts](file:///d:/agro-ai-java-project/frontend/vite.config.ts).
- **Production API URL:** Empty `build.env.VITE_API_BASE_URL` override is **removed**. Production builds no longer silently fall back to `http://localhost:8080/api/v1`.
- **Caching headers:**
  - `/assets/(.*)` → `Cache-Control: public, max-age=31536000, immutable` (safe: Vite outputs content-hashed JS, CSS, and WebP assets under `dist/assets/`).
  - `/` and `/index.html` → `Cache-Control: no-cache, no-store, must-revalidate`.
  - **Authenticated API responses:** Not proxied through `vercel.json` (frontend calls `VITE_API_BASE_URL` directly with `Authorization` header), so Vercel edge caching does not cache API payloads.
  - **Header nuance to verify post-deploy:** Because `rewrites` sends nested SPA routes (e.g., `/dashboard`, `/farms/:id`) to `/index.html`, confirm on the deployed Vercel preview URL that rewritten HTML responses receive `no-cache, no-store, must-revalidate` (if not, broaden the HTML header rule with a negative lookahead for `/assets/`).
- **Production build executed:**
  ```powershell
  pnpm --dir frontend run build
  ```
- **Exact result:** **PASS** — exit code `0`, `tsc -b && vite build`, `241 modules transformed`, built in **`1.17s`**.
  - `dist/index.html`: `7.91 kB` (`1.70 kB` gzip)
  - `dist/assets/index-p8m28Dwi.js`: `110.24 kB` (`26.65 kB` gzip)
  - `dist/assets/vendor-react-C3jhrzAF.js`: `257.84 kB` (`81.93 kB` gzip)
  - `dist/assets/vendor-firebase-DKTduR5t.js`: `519.03 kB` (`157.05 kB` gzip)
  - `dist/assets/vendor-utils-COOgfA9d.js`: `57.37 kB` (`21.27 kB` gzip)
  - Static WebP images in `dist/assets/`: `94.94 kB` + `132.01 kB` + `145.49 kB` + `402.51 kB` = **`774.95 kB`**
- **Required Vercel Environment Variables (Production & Preview):**
  - `VITE_API_BASE_URL` — actual HTTPS Spring Boot backend URL ending in `/api/v1` (no trailing slash)
  - `VITE_FIREBASE_API_KEY`
  - `VITE_FIREBASE_AUTH_DOMAIN`
  - `VITE_FIREBASE_PROJECT_ID`
  - `VITE_FIREBASE_STORAGE_BUCKET`
  - `VITE_FIREBASE_MESSAGING_SENDER_ID`
  - `VITE_FIREBASE_APP_ID`
  - *(Never put `AGROAI_AI_SERVICE_KEY`, Firebase Admin credentials, R2 secrets, or ESP32 device secrets into `VITE_*` variables.)*

---

## 4. Test Commands & Exact Results (Local vs. Production)

| Verification | Environment | Command | Result |
|---|---|---|---|
| Firestore security rules | **Local Emulator** | `firebase emulators:exec --only firestore --project demo-agroai "pnpm --dir frontend run test:rules"` | **PASS** (exit `0`, `31/31` tests, `13.89s`) |
| Frontend production build | **Local** | `pnpm --dir frontend run build` | **PASS** (exit `0`, `241` modules, `1.17s`) |
| Frontend unit tests *(prior run this task)* | **Local** | `pnpm test` (in `frontend/`) | **PASS** (exit `0`, `35/35` files, `200/200` tests) |
| Backend Maven tests *(prior run this task)* | **Local** | `.\mvnw.cmd test` (in `backend/`) | **PASS** (exit `0`, `438` run, `0` failed, `0` errors, `2` skipped) |
| AI service pytest *(prior run this task)* | **Local** | `ai-service\.venv\Scripts\python.exe -m pytest ai-service/tests -q` | **PASS** (exit `0`, `71` passed, `1` warning) |
| Live production verification | **Production** | — | **NOT TESTED** |

---

## 5. Live Integration Readiness

No local servers were listening (`8080`, `8000`, `5173`, `8085` all stopped), and no live cloud operations were executed. Local env files present (contents not read/printed): `ai-service/.env`, `frontend/.env.local`. Shell env var name detected (value not printed): `AGROAI_AI_SERVICE_KEY`. CLI tools available: `firebase`, `vercel`, `java 21.0.13`, `node v26.14.0`.

| Integration | Local Readiness | Live Production Status | Notes / Blockers |
|---|---|---|---|
| **Cloud Firestore** | Ready (`firestore.rules` tested `31/31`) | **NOT TESTED** | Needs `firebase deploy --only firestore:rules` and live composite index check (`AGROAI_NOTIFICATIONS_INDEXED_QUERIES`). |
| **Cloudflare R2** | Code unchanged; `provider` defaults to `local` in `application.yml` | **NOT TESTED** | `R2ImageStorageLiveSmokeTest` skipped; requires `AGROAI_STORAGE_PROVIDER=r2` and live R2 credentials. |
| **FastAPI AI Service** | Unit & multipart tests pass (`71 passed`) | **NOT TESTED** | Requires matching `AGROAI_AI_SERVICE_KEY` and `AGROAI_AI_SERVICE_BASE_URL` on backend. |
| **Vercel Frontend** | Build passes (`1.17s`), `vercel.json` fixed | **NOT TESTED** | Requires `VITE_API_BASE_URL` + 6 `VITE_FIREBASE_*` env vars configured in Vercel dashboard; verify live headers on preview deploy. |
| **ESP32 Telemetry** | Field isolation & unit tests pass | **NOT TESTED** | Physical ESP32 + FC-28 round-trip not executed in this session. |

---

## 6. Technical Assessment of Remaining Performance Issues (Not Modified)

1. **Tailwind CDN Migration (`frontend/index.html`):**
   - Currently loads `https://cdn.tailwindcss.com` with an inline `tailwind.config` defining Material-style CSS-variable color tokens (`rgb(var(--color-primary) / <alpha-value>)`).
   - **Impact:** Adds an extra render-blocking external script and runtime CSS generation in the browser.
   - **Recommendation:** Migrate to build-time Tailwind (`@tailwindcss/vite` or PostCSS plugin) in a dedicated styling PR with visual regression checks across light/dark modes and Bengali (`Hind Siliguri`) / English fonts.
2. **Python TFLite Inference Concurrency (`ai-service/app/services/disease_detection_service.py`):**
   - Uses a single `self._lock = threading.Lock()` around TFLite interpreter calls.
   - **Impact:** Java 21 virtual threads reduce backend waiting time, but concurrent image analyses hitting a single FastAPI worker still serialize on `_lock`.
   - **Recommendation:** Scale horizontally with multiple Uvicorn/Gunicorn worker processes or add a small pool of preloaded interpreters when concurrent upload volume justifies the RAM cost.
3. **Production API Latency vs. Controlled Benchmark:**
   - The `2.0×–8.0×` improvements came from a **simulated** `20 ms` Firestore RTT / `50 ms` AI RTT benchmark (`PerformanceBenchmarkTest`).
   - **Recommendation:** After staging deploy, measure real p50/p95/p99 latencies against Cloud Firestore and tune `AGROAI_MAX_PARALLEL_IO` (default `16`) and `AGROAI_CACHE_ENTITY_TTL_MS` (default `30000`) from observed telemetry.
4. **Browser Image & Asset Caching:**
   - Static marketing/login images are already optimized to WebP (`3,913.75 kB` → `774.95 kB`, `-80.2%`) and served from `/assets/` with `immutable` caching.
   - **Recommendation:** Verify `Cache-Control` headers on the deployed Vercel URL (especially nested SPA routes rewritten to `/index.html`) and consider lazy-loading below-the-fold images if Lighthouse flags LCP/offscreen bytes.

---

## 7. Recommended Deployment Sequence & Rollback

### Sequence
1. Review and commit changes on a branch/PR (when explicitly authorized), keeping secrets out of Git.
2. Rotate any previously exposed secrets (e.g., `AGROAI_AI_SERVICE_KEY`) in the secret stores of both backend and AI service.
3. Confirm `AGROAI_ALLOW_MOCK_TOKENS` is unset or `false` in production backend env.
4. Deploy updated `ai-service` (FastAPI) and verify its health endpoint.
5. Deploy updated `backend` (Spring Boot on **Java 21**) with production CORS origins, Firebase Admin credentials, R2 config, and `AGROAI_AI_SERVICE_*` env vars; verify `/actuator/health` and gzip compression.
6. Deploy `firestore.rules` (`firebase deploy --only firestore:rules`).
7. Set `VITE_API_BASE_URL` and `VITE_FIREBASE_*` in Vercel and deploy `frontend`.
8. Run post-deploy smoke tests (Owner/Manager/Observer/Farmer auth, `OBSERVER` `403` on applicant PII via API + Firestore, cross-farm `404`, blank-image `422 BLANK_IMAGE`, real leaf `200`, ESP32 FC-28 telemetry to assigned field only, and Vercel response headers).

### Rollback Considerations
- **Frontend (Vercel):** Instant rollback to previous deployment in Vercel dashboard.
- **Backend / AI Service:** Redeploy previous container/artifact tag. Note: `ScopedTtlCache` is in-memory and resets cleanly on restart; optional `async=true` on disease analysis defaults to `false`, so existing clients are unaffected.
- **Firestore Rules:** Redeploy the previous `firestore.rules` revision from Git (`5299ac7`) if an unexpected client rule denial occurs — *note that rolling back rules re-exposes `OBSERVER` direct reads on applicant PII, so prefer hotfixing forward.*
