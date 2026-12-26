# AgroAI — Controlled Staging Execution & Live Test Results

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Branch / Base Commit:** `main...origin/main` at `5299ac7`  
**Public Production Deployment:** **NOT PERFORMED**  
**Git Commits / Pushes:** **NOT PERFORMED**  
**Staging Deployment / Firestore Rules Deploy:** **NOT PERFORMED (awaiting explicit authorization, secret-rotation confirmation, and staging target URLs)**

---

## Recommendation for Public Production Deployment: **NO-GO**

Controlled staging deployment cannot proceed autonomously until the operator confirms:
1. Secret rotation is complete for all affected credential categories.
2. Actual staging URLs (`AGROAI_ALLOWED_ORIGINS` Vercel preview origin, `VITE_API_BASE_URL` staging backend URL, `AGROAI_AI_SERVICE_BASE_URL`).
3. Explicit authorization to deploy to staging and deploy `firestore.rules` to the staging Firebase project.

---

## 1. Environment-Variable Documentation Audit & Fix

### Fix Applied
- **[backend/.env.example](file:///d:/agro-ai-java-project/backend/.env.example):** Replaced `CORS_ALLOWED_ORIGINS` (not bound in code) with **`AGROAI_ALLOWED_ORIGINS`** to match [application-prod.yml](file:///d:/agro-ai-java-project/backend/src/main/resources/application-prod.yml) (`agroai.cors.allowed-origins: "${AGROAI_ALLOWED_ORIGINS}"`).

### Full Cross-File Audit Results
| File | Variables Checked | Mismatches Found |
|---|---|---|
| `backend/.env.example` | `SPRING_PROFILES_ACTIVE`, `SERVER_PORT`, `AGROAI_AI_SERVICE_*`, `AGROAI_IRRIGATION_*`, `AGROAI_LOCAL_IMAGE_DIR`, `AGROAI_ALLOWED_ORIGINS`, `FIREBASE_PROJECT_ID`, `GOOGLE_APPLICATION_CREDENTIALS` | **1 fixed** (`CORS_ALLOWED_ORIGINS` → `AGROAI_ALLOWED_ORIGINS`) |
| Root `.env.example` | All `FIREBASE_*`, `GOOGLE_APPLICATION_CREDENTIALS`, `AGROAI_*`, `TAVILY_API_KEY`, `OPENALEX_EMAIL`, `SEMANTIC_SCHOLAR_API_KEY`, `VITE_*` | **0 mismatches** |
| `ai-service/.env.example` | Checked against [config.py](file:///d:/agro-ai-java-project/ai-service/app/core/config.py) | **0 name mismatches** *(note: `config.py` also defines optional defaulted vars such as `AGROAI_DISEASE_MIN_CONFIDENCE`, `AGROAI_TFLITE_NUM_THREADS`, `AGROAI_DISEASE_MODEL_DIR`, `AGROAI_RESEARCH_OVERALL_DEADLINE_SEC`, `AGROAI_RESEARCH_MAX_CONCURRENT_JOBS`, `AGROAI_MIN_IMAGE_SIDE`, `AGROAI_MAX_IMAGE_SIDE`)* |
| `frontend/.env.example` | 6 × `VITE_FIREBASE_*` + `VITE_API_BASE_URL` | **0 mismatches** |
| `backend/src/main/resources/application-prod.yml` | `allow-mock-tokens: false` (hardcoded), fail-fast bindings for `AGROAI_ALLOWED_ORIGINS`, `GOOGLE_APPLICATION_CREDENTIALS`, `FIREBASE_PROJECT_ID`, `AGROAI_AI_SERVICE_BASE_URL`, `AGROAI_AI_SERVICE_KEY` | **0 mismatches** |

---

## 2. Pre-Staging Authorization Checklist

- [ ] Confirm secret rotation completed (Firebase Admin SDK key, Cloudflare R2 token, `AGROAI_AI_SERVICE_KEY`, IoT device keys, Wi-Fi passphrase).
- [ ] Provide exact staging Vercel preview origin for `AGROAI_ALLOWED_ORIGINS` (HTTPS, no wildcard `*`).
- [ ] Provide exact staging backend HTTPS URL for `VITE_API_BASE_URL` (ends with `/api/v1`, no trailing slash).
- [ ] Confirm `SPRING_PROFILES_ACTIVE=prod` (guarantees `allow-mock-tokens: false`).
- [ ] Confirm `AGROAI_STORAGE_PROVIDER=r2` with staging R2 bucket credentials.
- [ ] Explicitly authorize **staging deployment** and **staging Firestore rules deploy**:
  ```powershell
  firebase deploy --only firestore:rules --project <STAGING_FIREBASE_PROJECT_ID>
  ```

---

## 3. Live Staging Integration Checks (7/7 Currently BLOCKED)

None of the seven live checks have been executed yet because staging services are not deployed and no staging URLs/authorization have been provided. **No simulated or local result is counted as a live staging pass.**

| # | Check | Command / Procedure | Expected Behavior | Actual Result | Status |
|---|---|---|---|---|---|
| 1 | **Frontend → Backend** | Open Vercel preview URL; `curl -i "$STAGING_API/actuator/health"`; inspect browser Network tab | `200 UP`, CORS allows exact preview origin, `Content-Encoding: gzip` on JSON > 1 KB, zero `localhost` requests | Not executed — staging backend & Vercel preview not deployed | **BLOCKED** |
| 2 | **Backend → Firestore** | Authenticated farm/field read/write; request mismatched `farmId` | Real persistence works; mismatched `farmId` returns `404` | Not executed — staging backend & Firestore not configured | **BLOCKED** |
| 3 | **Backend → Cloudflare R2** | Upload valid leaf image via API; fetch via authenticated image proxy | `200/201` (not `503`), private object stored, proxy returns image bytes | Not executed — staging R2 credentials/deploy pending | **BLOCKED** |
| 4 | **Backend → FastAPI** | Backend AI availability check with rotated `AGROAI_AI_SERVICE_KEY`; direct unauthenticated call to FastAPI | Backend call succeeds; unauthenticated direct call returns `401/403` | Not executed — staging AI service not deployed | **BLOCKED** |
| 5 | **ESP32 → Telemetry API** | Send authenticated FC-28 POST to `/api/v1/iot/telemetry` for assigned Field A; query Field B / Normal Field | Reading persists under Field A only; Field B / Normal Field unaffected; unassigned key rejected | Not executed — staging endpoint & physical ESP32 test pending | **BLOCKED** |
| 6 | **Disease Analysis → Result Retrieval** | Upload solid-gray blank image; upload textured/real leaf image | Blank → `422 BLANK_IMAGE`; leaf → `200 COMPLETED` (or `202` + poll if `async=true`) with low-confidence disclaimer when score `< 0.45` | Not executed — staging AI service & backend pending | **BLOCKED** |
| 7 | **Authentication & Farm Role Authorization** | Send mock token; test `OBSERVER` vs `OWNER`/`MANAGER` vs applicant vs stranger on API + direct Firestore | Mock token → `401`; `OBSERVER` → `403` (API) / permission-denied (Firestore) on applicant PII; `OWNER`/`MANAGER`/applicant allowed | Not executed on live staging *(local Firestore Emulator passed `31/31` including `[RULE-31]`)* | **BLOCKED** |
