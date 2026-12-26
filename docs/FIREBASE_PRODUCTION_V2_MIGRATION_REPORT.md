# AgroAI Firebase Production V2 — Complete Integration, Security & Readiness Report

**Date:** 2026-12-27  
**Repository:** `D:\agro-ai-java-project` (branch `main`, ahead 36 prior to this commit, **not pushed**)  
**Old Firebase Project:** `agroai-dev` (preserved intact — **not** deleted or modified)  
**Target Firebase Project:** `agroai-production-v2` (`us-central1`)  
**Overall Status:** **`PARTIAL — ALL LOCAL WORK & 4/4 TEST SUITES PASS; RULES/INDEXES DEPLOY, GOOGLE SIGN-IN UI, DATA MIGRATION & HARDWARE PENDING`**

> **Production Readiness Notice:** Do **not** declare production ready until (1) `firestore.rules` & `firestore.indexes.json` are deployed to `agroai-production-v2`, (2) live browser authentication is verified, (3) data migration decision is executed/signed off, and (4) physical ESP32 hardware is re-provisioned and tested.

---

## 1. Status Matrix (Evidence-Based)

| # | Area | Status | Actual Evidence |
|---|---|---|---|
| 1 | Local config parity (`frontend/.env.local` & `backend`) | **PASS** | Both target `agroai-production-v2` (`authDomain`, `storageBucket`, `messagingSenderId=52765451236`, `appId`, `measurementId=G-WX6HY8E6WP`); rollback backup exists at `D:\agroai-secrets\frontend.env.local.agroai-dev.bak` |
| 2 | Replacement Admin SDK credential | **PASS** | `D:\agroai-secrets\agroai-production-v2-service-account.json` exists & validated (`type=service_account`, `project_id=agroai-production-v2`, no secrets printed). Old `agroai-dev` key preserved at `secrets/firebase-service-account.json` |
| 3 | `.gitignore` security hygiene | **PASS** | `.env`, `.env.*`, `secrets/`, `*service-account*.json`, `*firebase-adminsdk*.json`, `*.key`, `*.pem` all excluded; zero secrets staged |
| 4 | Firebase Admin SDK initialization | **PASS** | Live `GET /api/v1/health/firebase` verified earlier → `status: "UP"`, `projectId: "agr***v2"`, `firestoreStatus: "INITIALIZED"` |
| 5 | Actual Cloud Firestore R/W/D | **PASS** | Live REST smoke test via `agroai-production-v2` OAuth token on synthetic `_agroai_smoke_tests/healthcheck_*`: `WRITE 200`, `READ 200 (VALUE_MATCH: true)`, `DELETE 200` (zero real user records touched) |
| 6 | `firestore.rules` local security audit | **PASS** | All 227 lines inspected; **all 32 `allow write` / `allow read, write` rules evaluate to `if false`** (strict backend-Admin-only writes, owner-only `/users/{uid}`, RBAC farm/field checks, default deny on `/{document=**}`) |
| 7 | `firestore.indexes.json` local audit | **PASS** | **26 composite indexes** verified across 10 collections (including `notification_outbox` and `ai_analysis_results`) |
| 8 | **Firestore rules & indexes deployment** | **BLOCKED** | **Firebase CLI account (`suyabamin01@gmail.com`) cannot access `agroai-production-v2`** (`firebase projects:list` returned `No projects found.`) |
| 9 | Email/Password Auth (code audit) | **PASS** | Implemented across `LoginPage.tsx`, `RegistrationPage.tsx`, `ForgotPasswordPage.tsx`, `AccountSecurityPage.tsx`, `AuthContext.tsx` (sign-in, registration, verification email, password reset, sign-out, auth state listener) |
| 10 | **Google Sign-In (code audit)** | **PARTIAL** | Enabled in Firebase Console, **NOT wired in React UI** — zero references to `GoogleAuthProvider`, `signInWithPopup`, or `signInWithRedirect` in `frontend/src/` |
| 11 | Backend token verification & outage handling | **PASS** | `FirebaseAuthenticationFilter` verifies ID tokens, checks `AccountStatus.ACTIVE`, fails closed with clean JSON HTTP `503` on `DatabaseUnavailableException` / `RESOURCE_EXHAUSTED` |
| 12 | Live browser authentication | **NOT VERIFIED** | Requires authorized domains (`localhost`, `127.0.0.1`, Vercel domains) and real user sign-in against `agroai-production-v2` |
| 13 | Data migration (`agroai-dev` → `v2`) | **NOT MIGRATED** | `agroai-dev` untouched; `agroai-production-v2` is currently a fresh database |
| 14 | ESP32 / IoT integration | **NOT VERIFIED** | Firmware verified to transmit real `FC-28` + `DHT11` (no demo fallback); physical re-provisioning inside `agroai-production-v2` pending |
| 15 | AI service integration | **PASS** | Full pytest suite passed (`71 passed`); backend-to-FastAPI contracts & `X-AI-Service-Key` preserved (note: Colab training pipeline is separate) |
| 16 | Hybrid `TESTING` / `PRODUCTION` modes | **PASS** | Default & `application-prod.yml` locked to `PRODUCTION`; `TESTING` fills only 5 supplementary demo indicators (`N`, `P`, `K`, `SOIL_PH`, `RAINFALL`) and never overwrites `FC-28` or `DHT11` |
| 17 | Vercel frontend configuration | **PARTIAL** | Env var checklist documented below; do not place Admin SDK keys or `AGROAI_AI_SERVICE_KEY` in Vercel frontend vars |

---

## 2. Fresh Automated Regression Results (2026-12-27)

| Suite | Command | Result | Exact Counts | Duration |
|---|---|---|---|---|
| **Backend (full Maven)** | `.\mvnw.cmd test` | **PASS** | `449 run, 0 failed, 0 errors, 2 skipped` (`BUILD SUCCESS`) | `1m 24s` |
| **Frontend (full Vitest)** | `pnpm --dir frontend test` | **PASS** | `37/37` test files, `215/215` tests passed | `17.73s` |
| **Frontend (prod build)** | `pnpm --dir frontend run build` | **PASS** | `tsc -b && vite build`, `253` modules transformed | `2.23s` |
| **AI Service (full pytest)** | `pytest tests -q` | **PASS** | `71 passed, 1 warning` | `34.87s` |

*(No source code changed after these runs.)*

---

## 3. Complete `firestore.rules` & `firestore.indexes.json` Audit

### Security Rules (`firestore.rules`, 227 lines)
- **Zero client writes allowed:** Every single collection rule sets `allow write: if false;` or `allow read, write: if false;` — all mutations go exclusively through Spring Boot Admin SDK.
- **Strict private reads:**
  - `/users/{uid}`: owner only (`isOwner(uid)`).
  - `/quarantined_public_profiles`, `/notification_outbox`, `/asset_orders`, `/asset_order_history`, `/asset_confirmations`, `/field_costs`, `/field_cost_history`, `/annual_farm_audits`, `/field_images`, `/field_upload_history`, `/soil_telemetry`, `/ai_analysis_results`, `/disease_research_reports`, `/irrigation_plans`, `/field_activity`, `/iot_devices`, `/iot_device_bindings`: **all client reads & writes denied** (`backend API only`).
  - `/applications`, `/application_history`, `/application_messages`: candidate applicant or active `OWNER`/`MANAGER` only (`OBSERVER` excluded).
  - `/notifications`: recipient only (`resource.data.recipientUid == request.auth.uid`).
  - Default fallback `/{document=**}`: `allow read, write: if false;`.

### Composite Indexes (`firestore.indexes.json`, 26 total)

| Collection Group | Indexes |
|---|---:|
| `public_farms` | 8 |
| `ai_analysis_results` | 4 *(includes `evaluationTrigger`, `farmId`, `fieldId`, `createdAtEpochMs`, `__name__`)* |
| `field_upload_history` | 3 |
| `soil_telemetry` | 2 |
| `field_activity` | 2 |
| `disease_research_reports` | 2 |
| `notifications` | 2 |
| `field_images` | 1 |
| `irrigation_plans` | 1 |
| `notification_outbox` | 1 *(`status ASC`, `nextAttemptAtEpochMs ASC`, `__name__ ASC`)* |

---

## 4. Firebase CLI Deployment Blocker & Exact Manual Deploy Command

**Status:** `BLOCKED — Firebase CLI account cannot access agroai-production-v2.`

When ready, the project owner (or an IAM-authorized account with Editor/Owner + `roles/serviceusage.serviceUsageConsumer`) must run:

```powershell
firebase logout
firebase login
firebase projects:list   # confirm agroai-production-v2 appears
firebase deploy --project agroai-production-v2 --only firestore:rules,firestore:indexes
```

---

## 5. Data Migration Readiness Plan (`agroai-dev` → `agroai-production-v2`)

**Status:** **`NOT MIGRATED`** (`agroai-dev` remains completely untouched).

1. **Read-only backup first:** Export `agroai-dev` Firestore collections (`gcloud firestore export`) and Auth users (`firebase auth:export` with password hash parameters) into secure encrypted backup storage before any write.
2. **Preserve UIDs & relationships in dependency order:**
   1. Firebase Auth users + custom claims (`safeUid`, roles).
   2. `users`, `public_profiles`.
   3. `farms`, `farm_members`, `public_farms`.
   4. `fields`, `field_assignments`, `active_field_assignment_locks`.
   5. `iot_devices`, `iot_device_bindings` (or re-provision cleanly for fresh secrets).
   6. Historical collections: `soil_telemetry`, `field_images`, `field_upload_history`, `field_activity`, `ai_analysis_results`, `irrigation_plans`, `disease_research_reports`, `notifications`, `asset_orders`, `field_costs`, `annual_farm_audits`.
3. **Validation checklist:** Match document counts per collection, verify sample UID/farm/field foreign keys, confirm zero broken references, and confirm `agroai-dev` rollback remains intact.

---

## 6. ESP32 Re-Provisioning & Physical Verification Procedure

**Status:** **`NOT VERIFIED`** (firmware code intact; physical test against `agroai-production-v2` pending).

1. Sign in to AgroAI (`agroai-production-v2`) as an Owner → create/select Farm → create an `AUTOMATIC_IOT` Field → copy the one-time `deviceId` and `deviceSecret`.
2. Update local gitignored `iot/esp32-agroai-v1/include/secrets.h` (`AGROAI_API_BASE_URL="http://192.168.0.112:8080"`, new `AGROAI_DEVICE_ID` / `AGROAI_DEVICE_SECRET`).
3. Flash via PlatformIO:
   ```powershell
   & "C:\Users\HP\.platformio\penv\Scripts\pio.exe" run -d "D:\agro-ai-java-project\iot\esp32-agroai-v1" -e esp32dev-local -t upload
   ```
4. Monitor at `115200` baud and confirm `[FC-28]`, `[DHT11]`, and `[BACKEND] HTTP status: 200`, then confirm the live values & timestamps appear on the selected field dashboard.

---

## 7. Security Reminder on Extra Keys & Rollback

- **Downloads cleanup:** Remove unused keys in `C:\Users\HP\Downloads` (`fe45e834e5`, `5d37540b06`) and revoke any unused/exposed keys in **Google Cloud Console → IAM & Admin → Service Accounts → Keys**. Active key is `eb9bcd656c` at `D:\agroai-secrets\agroai-production-v2-service-account.json`.
- **Vercel frontend env vars (never include Admin SDK keys or `AGROAI_AI_SERVICE_KEY`):**
  `VITE_FIREBASE_API_KEY`, `VITE_FIREBASE_AUTH_DOMAIN`, `VITE_FIREBASE_PROJECT_ID`, `VITE_FIREBASE_STORAGE_BUCKET`, `VITE_FIREBASE_MESSAGING_SENDER_ID`, `VITE_FIREBASE_APP_ID`, `VITE_FIREBASE_MEASUREMENT_ID`, `VITE_API_BASE_URL`.
- **Rollback to `agroai-dev`:** Restore `D:\agroai-secrets\frontend.env.local.agroai-dev.bak` → `frontend\.env.local`, start Spring Boot with `FIREBASE_PROJECT_ID=agroai-dev` and `GOOGLE_APPLICATION_CREDENTIALS=D:\agro-ai-java-project\secrets\firebase-service-account.json`, and run `firebase use legacy`.
