# AgroAI — Staging Deployment Readiness & Live Integration Plan

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Branch / Base Commit:** `main...origin/main` at `5299ac7`  
**Git / Deploy Actions Performed:** **None** (no commit, no push, no deploy, no secret values printed or modified)

---

## Recommendation: **GO for Controlled Staging Deployment** (NO-GO for Public Production Until Live Matrix Passes)

All local automated verification is green, and `application-prod.yml` cleanly enforces mock-token disablement and fail-fast secret bindings. Proceed to **staging** only after completing **Phase 1 (Secret Rotation)** and setting the exact environment variables listed in Phases 2–3.

---

## Phase 1 — Secret Rotation Readiness (No Values Displayed)

Rotate each category **before** populating staging/production secret stores. Update only secret managers (never commit `.env` files, service-account JSONs, or device keys).

| Category | What to Rotate | Where to Update | Risk if Unrotated | Checklist |
|---|---|---|---|---|
| **Firebase Credentials & Service Accounts** | Admin SDK service-account JSON key(s) in Firebase Console / GCP IAM (`GOOGLE_APPLICATION_CREDENTIALS`) | Backend secret mount / env (`/secrets/firebase-service-account.json` or equivalent) | Full Firestore read/write bypass | [ ] Revoke old IAM key<br>[ ] Issue new least-privilege key<br>[ ] Confirm not in Git |
| **Cloudflare R2 Credentials** | R2 API token (`AGROAI_R2_ACCESS_KEY_ID`, `AGROAI_R2_SECRET_ACCESS_KEY`) scoped to private bucket only | Backend staging/prod env only (never `VITE_*`) | Unauthorized access to private crop images | [ ] Rotate token in Cloudflare R2<br>[ ] Restrict scope to single bucket<br>[ ] Verify `AGROAI_STORAGE_PROVIDER=r2` |
| **AI Service Auth Key** | Shared internal key (`AGROAI_AI_SERVICE_KEY`) generated via `python -c "import secrets; print(secrets.token_hex(32))"` | Both Backend and FastAPI AI Service secret stores | Unauthorized inference/research calls | [ ] Generate new 256-bit hex key<br>[ ] Update backend + AI service together<br>[ ] Confirm key absent from frontend |
| **IoT Device Secrets** | Per-device ESP32 bearer/API keys stored hashed/bound in `iot_devices` / firmware config | Backend device registry + ESP32 firmware flash / config | Spoofed soil-moisture telemetry | [ ] Rotate test/staging device keys<br>[ ] Re-bind only to intended field ID<br>[ ] Reject unassigned device keys |
| **Wi-Fi Credentials** | Local/staging SSID & passphrase used by ESP32 bench testing | Local device firmware only (never in Git) | Unauthorized LAN access | [ ] Change dev/staging Wi-Fi passphrase if ever shared/logged<br>[ ] Keep out of repo |

> **Optional Third-Party Keys (AI Service):** Also check `TAVILY_API_KEY` and `SEMANTIC_SCHOLAR_API_KEY` if previously shared; keep backend-only.

---

## Phase 2 — Vercel Preview Readiness (`frontend/`)

### Verified Configuration
- **Build & Routing ([frontend/vercel.json](file:///d:/agro-ai-java-project/frontend/vercel.json)):**
  - `framework`: `"vite"`
  - Empty `build.env.VITE_API_BASE_URL` override: **removed**
  - SPA fallback rewrite: `/(.*)` → `/index.html`
  - Caching headers:
    - `/assets/(.*)` → `Cache-Control: public, max-age=31536000, immutable`
    - `/` and `/index.html` → `Cache-Control: no-cache, no-store, must-revalidate`
  - **API request destinations:** Frontend calls `VITE_API_BASE_URL` directly (not proxied through Vercel), so authenticated API responses are never cached by Vercel edge rules.
  - **Post-deploy header check:** Verify that nested SPA routes rewritten to `/index.html` (e.g., `/dashboard`, `/farms/:id`) return `no-cache, no-store, must-revalidate`.
- **Production build:** Verified passing (`pnpm --dir frontend run build`, exit `0`, `241` modules, `1.17s`).

### Localhost Scan Findings (`frontend/src`, non-test files)
| File | Finding | Staging/Prod Impact |
|---|---|---|
| `services/apiClient.ts:7` | `import.meta.env.DEV ? 'http://localhost:8080/api/v1' : ''` | **Safe.** Never falls back to `localhost` in production builds. |
| `pages/ExploreFarmsPage.tsx:11` | Default param `baseUrl = apiClient.defaults.baseURL \|\| 'http://localhost:8080/api/v1'` | **Low risk if `VITE_API_BASE_URL` is set**, but will hit `localhost` if unset. Set `VITE_API_BASE_URL` in Vercel (recommended follow-up: tighten later). |
| `pages/RegistrationPage.tsx:115` | Hardcoded `(http://localhost:8080)` inside a user-facing network-error message | **Cosmetic/UX only.** Update message in a future cleanup PR. |
| `services/firebase.ts:40–41` | Emulator hosts (`127.0.0.1:9099`, `127.0.0.1:8085`) | Only used when emulator mode is explicitly enabled. |
| `IoTDeviceConnectionPanel.tsx:151`, `firmwareDownload.ts:37` | Placeholder / `LOCAL_DEVELOPMENT` mode LAN address (`192.168.0.106:8080`) | Expected for local firmware generation UI. |

### Exact Vercel Environment-Variable Checklist (Preview & Production)
Set in **Vercel → Project Settings → Environment Variables** (no trailing slash on URL):
- [ ] `VITE_API_BASE_URL` = `https://<staging-backend-host>/api/v1`
- [ ] `VITE_FIREBASE_API_KEY`
- [ ] `VITE_FIREBASE_AUTH_DOMAIN`
- [ ] `VITE_FIREBASE_PROJECT_ID`
- [ ] `VITE_FIREBASE_STORAGE_BUCKET`
- [ ] `VITE_FIREBASE_MESSAGING_SENDER_ID`
- [ ] `VITE_FIREBASE_APP_ID`
- [ ] Confirm **zero** private backend keys (`AGROAI_*`, `GOOGLE_*`, `R2_*`, `TAVILY_*`) exist in Vercel frontend vars.

---

## Phase 3 — Backend Staging Readiness (`backend/`)

Verified directly against [application.yml](file:///d:/agro-ai-java-project/backend/src/main/resources/application.yml) and [application-prod.yml](file:///d:/agro-ai-java-project/backend/src/main/resources/application-prod.yml):

| Check | Actual Setting (`SPRING_PROFILES_ACTIVE=prod`) | Status |
|---|---|---|
| **Mock token auth** | `agroai.security.allow-mock-tokens: false` (hardcoded in `application-prod.yml`) | **PASS** |
| **CORS origins** | `agroai.cors.allowed-origins: "${AGROAI_ALLOWED_ORIGINS}"` (fails fast if unset) | **CONFIG REQUIRED** |
| **Env template mismatch** | **`backend/.env.example` erroneously lists `CORS_ALLOWED_ORIGINS`**, which is NOT bound in code. Use **`AGROAI_ALLOWED_ORIGINS`** (comma-separated exact Vercel origin(s)). | **WARNING — DOC MISMATCH** |
| **Firebase Admin** | `GOOGLE_APPLICATION_CREDENTIALS` & `FIREBASE_PROJECT_ID` (required, fail fast) | **CONFIG REQUIRED** |
| **AI Service** | `AGROAI_AI_SERVICE_BASE_URL` & `AGROAI_AI_SERVICE_KEY` (required, fail fast) | **CONFIG REQUIRED** |
| **Storage (R2)** | `AGROAI_STORAGE_PROVIDER=r2` + `AGROAI_R2_ENDPOINT`, `AGROAI_R2_ACCESS_KEY_ID`, `AGROAI_R2_SECRET_ACCESS_KEY`, `AGROAI_R2_PRIVATE_BUCKET` (`none` returns `503` on upload) | **CONFIG REQUIRED** |
| **Health endpoints** | `/actuator/health`, `/actuator/info` exposed; `show-details: when-authorized` | **PASS** |
| **Timeouts** | AI status `5000 ms`, inference `20000 ms`, research `110000 ms`, parallel IO `10000 ms`, graceful shutdown `20s` | **PASS** |
| **Logging** | `root: WARN`, `com.agroai: INFO` with `[rid=%X{requestId:-}]` pattern | **PASS** |
| **Virtual Threads / Compression** | `spring.threads.virtual.enabled: true`; `server.compression.enabled: true` (`min-response-size: 1024`) | **PASS** |

---

## Phase 4 — Firestore Readiness

- **Reviewed rules:** [firestore.rules](file:///d:/agro-ai-java-project/firestore.rules) (`isFarmManager(farmId)` restricts `applications`, `application_history`, and `application_messages` to applicant or active `OWNER`/`MANAGER`).
- **Emulator verification (executed previously in this session):**
  - Command: `firebase emulators:exec --only firestore --project demo-agroai "pnpm --dir frontend run test:rules"`
  - Result: **PASS** — exit `0`, **`31/31` tests** (`13.89s`), including `[RULE-31]` covering `MANAGER` (allow), `OBSERVER` (deny), and revoked `MANAGER` (deny).
- **Prepared deployment command (DO NOT run until explicitly authorized):**
  ```powershell
  firebase deploy --only firestore:rules --project <STAGING_FIREBASE_PROJECT_ID>
  ```
- **Post-deployment authorization checks:**
  1. Confirm `OBSERVER` receives permission-denied on direct Firestore reads of `applications`, `application_history`, and `application_messages`.
  2. Confirm active `OWNER` and `MANAGER` can read those collections for their farm.
  3. Confirm applicant can read only their own application records.
  4. Confirm any unauthenticated / cross-farm client read is denied and all client writes fail.

---

## Phase 5 — Live Staging Integration Test Plan (Execute After Staging Is Up)

> **Status:** All 7 live checks below are **NOT TESTED** because staging services are not yet deployed/running.

1. **Frontend → Backend:**
   - Open Vercel preview URL; verify `GET <STAGING_API>/actuator/health` returns `200` and browser requests hit `<STAGING_API>` (not `localhost`) with valid CORS headers and `Content-Encoding: gzip` on JSON responses > 1 KB.
2. **Backend → Firestore:**
   - Call authenticated farm/field endpoints; verify real read/write persistence and cross-farm isolation (`404` on mismatched `farmId`).
3. **Backend → Cloudflare R2:**
   - Upload a valid crop leaf image through the API; verify `201/200` (not `503`), private bucket object created, and authenticated image proxy download returns image bytes.
4. **Backend → FastAPI:**
   - Verify backend AI availability check succeeds with the rotated `AGROAI_AI_SERVICE_KEY`; verify direct unauthenticated request to FastAPI is rejected (`401/403`).
5. **ESP32 → Telemetry API:**
   - Send authenticated FC-28 soil-moisture POST to `/api/v1/iot/telemetry` for assigned Field A; verify persisted reading appears in Field A only, Normal Field/Field B remain unaffected, and unassigned device key is rejected.
6. **Disease Analysis → Result Retrieval:**
   - Upload a solid-gray blank image → expect **`422 BLANK_IMAGE`**.
   - Upload a real/textured leaf image → expect **`200 COMPLETED`** (or `202` + poll if `async=true`) with honest low-confidence disclaimer when score `< 0.45`.
7. **Authentication & Farm-Role Authorization:**
   - Verify mock tokens are rejected by staging backend (`401`).
   - Verify `OBSERVER` receives `403` on applicant PII API endpoints and permission-denied on direct Firestore reads.
   - Verify `OWNER`/`MANAGER` succeed and non-members are denied.

---

## Phase 6 — Commands Executed, Actual Results & Unverified Summary

| Command / Check | Status | Exact Result |
|---|---|---|
| Local backend tests (`.\mvnw.cmd test`) *(baseline)* | **PASS** | `438` run, `0` failed, `0` errors, `2` skipped |
| Local frontend tests (`pnpm test`) *(baseline)* | **PASS** | `35/35` files, `200/200` tests |
| Local frontend build (`pnpm --dir frontend run build`) | **PASS** | exit `0`, `241` modules, `1.17s` |
| Local AI service pytest *(baseline)* | **PASS** | `71` passed, `1` warning |
| Firestore Emulator rules (`firebase emulators:exec ... test:rules`) | **PASS** | exit `0`, `31/31` tests, `13.89s` |
| Frontend `localhost` scan (this turn) | **PASS (with 2 notes)** | See Phase 2 (`ExploreFarmsPage.tsx:11`, `RegistrationPage.tsx:115`) |
| Backend `application-prod.yml` & CORS audit (this turn) | **PASS (with doc note)** | Caught `CORS_ALLOWED_ORIGINS` vs `AGROAI_ALLOWED_ORIGINS` mismatch |
| Live staging services (1–7 in Phase 5) | **NOT TESTED** | Pending staging deployment & secret rotation |

### Security Risks to Close Before Opening Staging
- Rotate any previously exposed secrets (Phase 1) before deploying.
- Ensure `AGROAI_ALLOWED_ORIGINS` lists exact Vercel preview/production HTTPS origins (never `*`).
- Verify `ExploreFarmsPage.tsx` does not fall back to `localhost` because `VITE_API_BASE_URL` is always populated in Vercel.

### Rollback Procedure
- **Vercel Frontend:** Promote the previous known-good deployment in the Vercel dashboard (instant).
- **Backend / FastAPI:** Redeploy the previous container/artifact tag; in-memory `ScopedTtlCache` resets cleanly on restart.
- **Firestore Rules:** Redeploy prior `firestore.rules` only if an urgent regression occurs *(prefer hotfixing forward to avoid re-exposing `OBSERVER` reads on applicant PII)*.
- **Secrets:** Keep rollback note that revoked keys cannot be restored — rotate forward if needed.
