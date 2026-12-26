# AgroAI — Concise Staging Deployment Execution Checklist

**Status:** Ready to execute once **secret rotation confirmation**, **staging URLs**, and **explicit deployment authorization** are provided.  
**Current Gate:** **NO DEPLOYMENT PERFORMED** | **No commits/pushes** | **7/7 live integration checks remain `BLOCKED`**  
**Full Details:** [STAGING_LIVE_TEST_RESULTS.md](file:///d:/agro-ai-java-project/STAGING_LIVE_TEST_RESULTS.md) | [STAGING_DEPLOYMENT_READINESS.md](file:///d:/agro-ai-java-project/STAGING_DEPLOYMENT_READINESS.md)

> **Safety Rule:** Every command below uses explicit **staging** placeholders (`<STAGING_FIREBASE_PROJECT_ID>`, `<STAGING_BACKEND_URL>`, `<STAGING_VERCEL_PREVIEW_ORIGIN>`, `<STAGING_AI_SERVICE_URL>`). **Never** substitute production project IDs or production domains. **Never** print or commit secret values.

---

## Step 1 — Pre-Execution Inputs (Operator Confirmation Required)
- [ ] Secret rotation confirmed complete for: Firebase Admin SDK key, Cloudflare R2 token, `AGROAI_AI_SERVICE_KEY`, IoT device keys, and Wi-Fi passphrase.
- [ ] `<STAGING_FIREBASE_PROJECT_ID>` confirmed (**not** the production project ID).
- [ ] `<STAGING_VERCEL_PREVIEW_ORIGIN>` confirmed (HTTPS, no trailing slash, no `*`).
- [ ] `<STAGING_BACKEND_URL>` confirmed (HTTPS, API base is `<STAGING_BACKEND_URL>/api/v1`).
- [ ] `<STAGING_AI_SERVICE_URL>` confirmed (private/internal HTTPS URL).
- [ ] Explicit authorization granted to deploy **staging services** and **staging Firestore rules**.

## Step 2 — Deploy Staging AI Service (`ai-service/`)
- [ ] Inject rotated `AGROAI_AI_SERVICE_KEY` (and optional `TAVILY_API_KEY` / `SEMANTIC_SCHOLAR_API_KEY`) into the staging AI service secret store.
- [ ] Set `APP_ENV=staging`, `ALLOWED_BACKEND_ORIGINS=<STAGING_BACKEND_URL>`, `AGROAI_DISEASE_MIN_CONFIDENCE=0.45`.
- [ ] Deploy `ai-service` to staging only.
- [ ] Verify AI service health endpoint returns `200` and unauthenticated inference call returns `401/403`.

## Step 3 — Deploy Staging Backend (`backend/`, Java 21)
- [ ] Set staging backend environment variables:
  - `SPRING_PROFILES_ACTIVE=prod` *(guarantees `allow-mock-tokens: false`)*
  - `AGROAI_ALLOWED_ORIGINS=<STAGING_VERCEL_PREVIEW_ORIGIN>`
  - `FIREBASE_PROJECT_ID=<STAGING_FIREBASE_PROJECT_ID>`
  - `GOOGLE_APPLICATION_CREDENTIALS=<PATH_TO_STAGING_SERVICE_ACCOUNT_JSON>`
  - `AGROAI_AI_SERVICE_BASE_URL=<STAGING_AI_SERVICE_URL>`
  - `AGROAI_AI_SERVICE_KEY=<ROTATED_SHARED_KEY>`
  - `AGROAI_STORAGE_PROVIDER=r2` + staging `AGROAI_R2_ENDPOINT`, `AGROAI_R2_ACCESS_KEY_ID`, `AGROAI_R2_SECRET_ACCESS_KEY`, `AGROAI_R2_PRIVATE_BUCKET`
- [ ] Confirm `AGROAI_ALLOW_MOCK_TOKENS` is unset or `false`.
- [ ] Deploy backend to staging only (Java 21 runtime).
- [ ] Verify:
  ```powershell
  curl.exe -i -H "Accept-Encoding: gzip" "<STAGING_BACKEND_URL>/actuator/health"
  ```
  Expect `HTTP 200` and `UP` (not `localhost`).

## Step 4 — Deploy Staging Firestore Rules
- [ ] Confirm active Firebase CLI target is **staging**, never production:
  ```powershell
  firebase deploy --only firestore:rules --project <STAGING_FIREBASE_PROJECT_ID>
  ```
- [ ] Verify `OBSERVER` cannot directly read `applications`, `application_history`, or `application_messages`.

## Step 5 — Deploy Vercel Preview (`frontend/`)
- [ ] In **Vercel → Project Settings → Environment Variables** (Preview scope only):
  - `VITE_API_BASE_URL=<STAGING_BACKEND_URL>/api/v1` *(no trailing slash)*
  - `VITE_FIREBASE_API_KEY` (staging Firebase web config)
  - `VITE_FIREBASE_AUTH_DOMAIN` (staging)
  - `VITE_FIREBASE_PROJECT_ID=<STAGING_FIREBASE_PROJECT_ID>`
  - `VITE_FIREBASE_STORAGE_BUCKET` (staging)
  - `VITE_FIREBASE_MESSAGING_SENDER_ID` (staging)
  - `VITE_FIREBASE_APP_ID` (staging)
- [ ] Confirm **zero** `AGROAI_*`, `GOOGLE_*`, `R2_*`, or `TAVILY_*` vars are set in Vercel.
- [ ] Trigger **Preview** deployment only (do **not** promote to Production):
  ```powershell
  vercel --cwd frontend
  ```
- [ ] Verify `/assets/*` returns `Cache-Control: public, max-age=31536000, immutable` and `/` + nested SPA routes return `no-cache, no-store, must-revalidate`.

## Step 6 — Execute & Record the 7 Live Staging Checks
All 7 remain **`BLOCKED`** until executed against staging. Update [STAGING_LIVE_TEST_RESULTS.md](file:///d:/agro-ai-java-project/STAGING_LIVE_TEST_RESULTS.md) with actual HTTP status codes and outputs:
- [ ] **Check 1:** Frontend → Backend (`200 UP`, CORS, gzip, no `localhost`)
- [ ] **Check 2:** Backend → Firestore (real read/write, cross-farm `404`)
- [ ] **Check 3:** Backend → Cloudflare R2 (upload `200/201`, private proxy fetch)
- [ ] **Check 4:** Backend → FastAPI (availability OK, unauth direct call `401/403`)
- [ ] **Check 5:** ESP32 → Telemetry API (Field A only, Field B/Normal isolated, unassigned rejected)
- [ ] **Check 6:** Disease Analysis → Result Retrieval (blank → `422 BLANK_IMAGE`, leaf → `200`/`202`)
- [ ] **Check 7:** Auth & Farm Role Authorization (mock token → `401`, `OBSERVER` → `403`/denied on PII)

## Step 7 — Rollback (If Any Check Fails)
- **Vercel Preview:** Abandon preview URL (production untouched).
- **Backend / AI Service:** Redeploy previous staging artifact/tag.
- **Firestore Rules:** Re-verify or redeploy prior staging rules revision only if required *(prefer hotfixing forward to avoid re-exposing `OBSERVER` reads on applicant PII)*.
