# AgroAI Firebase Integration & Migration Readiness Report — `agroai-production-v2`

**Date:** 2026-12-27  
**Repository:** `D:\agro-ai-java-project` (branch `main`)  
**Previous Firebase Project:** `agroai-dev` (preserved intact — **not** deleted or modified)  
**Target Firebase Project:** `agroai-production-v2` (`us-central1`)  
**Overall Status:** **`PARTIAL — CODE & TEMPLATES READY; SERVICE ACCOUNT CREDENTIAL & CLOUD CUTOVER PENDING`**

> **Critical Safety Gate:** Local `secrets/firebase-service-account.json` currently belongs to **`project_id=agroai-dev`**. Switching `frontend/.env.local` alone to `agroai-production-v2` without the matching `agroai-production-v2` Admin SDK service account JSON would break token verification (`FirebaseConfig` rejects mismatched project IDs by design). Therefore, `frontend/.env.local` and `secrets/firebase-service-account.json` were **not** swapped prematurely.

---

## 1. Initial Audit — Every `agroai-dev` Dependency

| File | Current Reference | Action Taken |
|---|---|---|
| `.firebaserc` | `"default": "agroai-dev"` | Updated: `"default"` / `"production"` → `agroai-production-v2`, `"legacy"` → `agroai-dev` |
| `frontend/.env.example` | Missing `VITE_FIREBASE_MEASUREMENT_ID` | Updated with `VITE_FIREBASE_MEASUREMENT_ID` and `agroai-production-v2` template defaults (no secrets) |
| `frontend/src/services/firebase.ts` | Comment referenced `agroai-dev` | Updated comment; modular SDK (`initializeApp`, `getAuth`, `getFirestore`, `analyticsPromise` guarded by `isSupported()`) preserved unchanged |
| `frontend/src/services/firebase.test.ts` | Hardcoded `toBe('agroai-dev')` | Made environment-driven (`non-empty string`) |
| `frontend/.env.local` *(gitignored)* | Currently points to `agroai-dev` | **Left untouched** until `agroai-production-v2` service account JSON is placed |
| `secrets/firebase-service-account.json` *(gitignored)* | Currently `project_id=agroai-dev` | **Required manual step** (download new key from Firebase Console → Project Settings → Service accounts) |
| `backend/src/main/java/com/agroai/config/FirebaseConfig.java` | Dynamic (`GOOGLE_APPLICATION_CREDENTIALS` + `FIREBASE_PROJECT_ID`) | Already project-agnostic with strict project-ID mismatch protection |
| `backend/.env.example` | Generic commented Firebase vars | Updated with `AGROAI_DATA_MODE=PRODUCTION` and `agroai-production-v2` examples |
| `firestore.rules` | Production backend-API-only / strict RBAC rules | Preserved intact — deploy to `agroai-production-v2` once authenticated |
| `firestore.indexes.json` | 26 composite indexes (incl. new `ai_analysis_results` index) | Ready to deploy to `agroai-production-v2` |
| `FirebaseAdminSdkLiveVerificationTest.java`, `FirebaseLiveEndToEndVerificationTest.java` | Opt-in live verification tests targeting `agroai-dev` | Left as-is until cutover completes |

---

## 2. Exact Manual Steps to Complete Cutover to `agroai-production-v2`

### Step A — Download & Place the Admin SDK Service Account Key
1. Firebase Console → select **`agroai-production-v2`** → **Project Settings** → **Service accounts** → **Generate new private key**.
2. Save the JSON **outside Git** (e.g., `D:\agroai-secrets\agroai-production-v2-service-account.json`) — **never commit it**.
3. Set backend environment variables before starting Spring Boot:
   ```powershell
   $env:FIREBASE_PROJECT_ID = "agroai-production-v2"
   $env:GOOGLE_APPLICATION_CREDENTIALS = "D:\agroai-secrets\agroai-production-v2-service-account.json"
   $env:AGROAI_DATA_MODE = "TESTING"   # or "PRODUCTION"
   ```

### Step B — Update Local Frontend `.env.local` (after Step A)
Replace the `VITE_FIREBASE_*` values in `frontend/.env.local` with your `agroai-production-v2` Web App values:
- `VITE_FIREBASE_API_KEY`
- `VITE_FIREBASE_AUTH_DOMAIN=agroai-production-v2.firebaseapp.com`
- `VITE_FIREBASE_PROJECT_ID=agroai-production-v2`
- `VITE_FIREBASE_STORAGE_BUCKET=agroai-production-v2.firebasestorage.app`
- `VITE_FIREBASE_MESSAGING_SENDER_ID=52765451236`
- `VITE_FIREBASE_APP_ID=1:52765451236:web:9dec03ab11fec5c4051df1`
- `VITE_FIREBASE_MEASUREMENT_ID=G-WX6HY8E6WP`
- Keep `VITE_API_BASE_URL=http://localhost:8080/api/v1`

### Step C — Add Authorized Domains for Google Sign-In
Firebase Console (`agroai-production-v2`) → **Authentication** → **Settings** → **Authorized domains**:
- Ensure `localhost`, `127.0.0.1`, and your Vercel production/preview domain(s) are listed.

### Step D — Deploy Firestore Security Rules & Composite Indexes
```powershell
firebase deploy --project agroai-production-v2 --only firestore:rules,firestore:indexes
```

### Step E — Configure Vercel Frontend Environment Variables
Set the 7 `VITE_FIREBASE_*` keys above + `VITE_API_BASE_URL=<deployed-backend-url>` in Vercel Project Settings → Environment Variables. **Never** add `GOOGLE_APPLICATION_CREDENTIALS` or `AGROAI_AI_SERVICE_KEY` to Vercel frontend variables.

---

## 3. Data Migration Readiness (`agroai-dev` → `agroai-production-v2`)

**Status: `NOT MIGRATED` (Explicit authorization & backup required)**

Collections to assess/export from `agroai-dev` (preserving original document IDs & UIDs):
- `users`, `public_profiles`
- `farms`, `farm_members`, `public_farms`
- `fields`, `field_assignments`, `active_field_assignment_locks`
- `iot_devices` (re-verify device provisioning & field bindings after migration)
- `soil_telemetry`, `field_images`, `field_upload_history`, `field_activity`
- `ai_analysis_results`, `irrigation_plans`, `disease_research_reports`
- `notifications`, `notification_outbox`
- Asset Supply / Costs / Audits (`asset_orders`, `field_costs`, `annual_farm_audits`)
- **Firebase Auth users & password hashes** (`firebase auth:export` / `auth:import` with project hash config)

> Do **not** delete, overwrite, or reset `agroai-dev` until migration is verified complete.

---

## 4. Firestore Quota Optimizations Already In Place
- `FirestoreUserRepository.findPrivateProfile()` caches private profiles with `ScopedTtlCache` (`30s` TTL, max `2000`, immediate invalidation on every write).
- `FirebaseAuthenticationFilter` and `GlobalExceptionHandler` catch `DatabaseUnavailableException`, fail closed, and return clean JSON **HTTP `503`** (distinguishing `RESOURCE_EXHAUSTED`).
- Missing `ai_analysis_results` composite index (`evaluationTrigger`, `farmId`, `fieldId`, `createdAtEpochMs`, `__name__`) added to `firestore.indexes.json`.

---

## 5. Rollback Instructions
1. Point `FIREBASE_PROJECT_ID=agroai-dev` and `GOOGLE_APPLICATION_CREDENTIALS` back to the `agroai-dev` service account JSON.
2. Restore `agroai-dev` `VITE_FIREBASE_*` values in `frontend/.env.local` (or Vercel).
3. Use `firebase use legacy` (already configured in `.firebaserc`).
4. Restart Spring Boot and rebuild/redeploy frontend.
