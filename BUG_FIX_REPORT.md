# AgroAI — Bug Fix Report

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Base Commit:** `5299ac7` (`main...origin/main`, all changes currently uncommitted)  
**Plan Reference:** [AUDIT_AND_FIX_PLAN.md](file:///d:/agro-ai-java-project/AUDIT_AND_FIX_PLAN.md)

## Summary

All identified P0 security vulnerabilities, P1 functional/config bugs, and the pre-existing Windows CRLF test failure were resolved without rebuilding the project or removing existing features.

| ID | Severity | Status | Area | Files Changed |
|---|---|---|---|---|
| SEC-01 | P0 | **FIXED AND TESTED** | Mock-token default | `backend/src/main/resources/application.yml`, `DefaultFirebaseTokenVerifierUnitTest.java` |
| SEC-02 | P0 | **FIXED AND TESTED** | Applicant PII & cross-farm check (backend) | `JobApplicationService.java`, `RecruitmentController.java`, `ApplicationControllerIntegrationTest.java` |
| SEC-03 | P0 | **FIXED BUT NOT FULLY VERIFIED** | Applicant PII direct read rules (Firestore) | `firestore.rules` |
| SEC-04 | P0 | **FIXED AND TESTED** | Production `localhost:8080` API fallback | `frontend/src/services/apiClient.ts` *(minimal 1-line edit)* |
| CFG-01 | P1 | **FIXED BUT NOT FULLY VERIFIED** | Vercel env override & cache headers | `frontend/vercel.json` |
| AI-01 | P1 | **FIXED AND TESTED** | Blank-image rejection & low-confidence warning | `ai-service/app/core/config.py`, `ai-service/app/services/disease_detection_service.py`, `ai-service/tests/test_disease_validation.py`, `ai-service/tests/test_disease_detection.py` |
| AI-02 | P1 | **FIXED AND TESTED** | Telemetry context key typo | `backend/src/main/java/com/agroai/service/DiseaseResearchService.java` |
| TEST-01 | P2 | **FIXED AND TESTED** | Windows CRLF assertion mismatch | `frontend/src/pages/CrossFieldHistoryIsolation.test.tsx` |

## Detailed Fixes

### SEC-01 — Mock Token Authentication Default (`FIXED AND TESTED`)
- **Root Cause:** `agroai.security.allow-mock-tokens` defaulted to `true` in `backend/src/main/resources/application.yml`.
- **Fix:** Changed default to `false` so mock tokens are rejected unless explicitly enabled for local development.
- **Verification:** `DefaultFirebaseTokenVerifierUnitTest` + full `mvnw test` (`438 run, 0 failed`).

### SEC-02 — Applicant Privacy & Cross-Farm Authorization (`FIXED AND TESTED`)
- **Root Cause:** `OBSERVER` farm members could read applicant PII, history, and messages; `RecruitmentController.getApplication` skipped verifying that the application belonged to the requested `farmId`.
- **Fix:**
  - Restricted applicant PII, history, and message reads in `JobApplicationService.java` to the applicant or active `OWNER`/`MANAGER` members.
  - Added `getApplicationByIdForFarm(farmId, applicationId, user)` in `RecruitmentController.java`.
- **Verification:** `ApplicationControllerIntegrationTest` (`403` for `OBSERVER`, `404` for cross-farm access) + full `mvnw test`.

### SEC-03 — Firestore Direct-Read Rules for Applicant PII (`FIXED BUT NOT FULLY VERIFIED`)
- **Root Cause:** `firestore.rules` used `isFarmMember(farmId)` on `applications`, `application_history`, and `application_messages`, allowing `OBSERVER` users to bypass the backend restriction via direct Firestore reads.
- **Fix:** Added `isFarmManager(farmId)` (`ACTIVE` membership with `role in ['OWNER', 'MANAGER']`) and restricted read rules on those three collections to applicant or `isFarmManager(farmId)`.
- **Why not fully verified:** Rules syntax and logic were reviewed directly, but the Firestore Rules emulator and live production rules deployment were **NOT TESTED** in this session.

### SEC-04 — Production `localhost:8080` API Fallback (`FIXED AND TESTED`)
- **Root Cause:** `frontend/src/services/apiClient.ts` silently fell back to `http://localhost:8080/api/v1` whenever `VITE_API_BASE_URL` was unset, including in production builds.
- **Fix (Protected File Note):** Applied a minimal 1-line edit to line 5 of `frontend/src/services/apiClient.ts` so the `http://localhost:8080/api/v1` fallback applies **only** when `import.meta.env.DEV` is true. No other logic, headers, methods, retries, or error handling were modified, and no other protected frontend fetcher files (`monitoringService.ts`, `farmService.ts`, `fieldService.ts`, `farmAiInsights.ts`, `firebase.ts`, etc.) were edited.
- **Verification:** `pnpm test` (`200 passed`) + `pnpm run build` (`vite build` succeeded).

### CFG-01 — Vercel Empty Env Override & Caching Headers (`FIXED BUT NOT FULLY VERIFIED`)
- **Root Cause:** `frontend/vercel.json` contained an empty `"build": { "env": { "VITE_API_BASE_URL": "" } }` override and applied `no-cache, no-store, must-revalidate` globally to `/(.*)`, preventing browser caching of hashed immutable JS/CSS/WebP assets.
- **Fix:** Removed the empty env override; configured `public, max-age=31536000, immutable` for `/assets/(.*)` and kept `no-cache, no-store, must-revalidate` only for `/` and `/index.html`.
- **Why not fully verified:** Live Vercel deployment header verification has not yet been executed.

### AI-01 — Blank Image Rejection & Low-Confidence Disclaimer (`FIXED AND TESTED`)
- **Root Cause:** Solid-color/blank images silently passed preprocessing and returned a disease classification; low-confidence scores had no configurable warning threshold.
- **Fix:**
  - Added `DISEASE_MIN_CONFIDENCE: float = float(os.getenv("AGROAI_DISEASE_MIN_CONFIDENCE", "0.45"))` in `ai-service/app/core/config.py`.
  - Rejected near-zero-variance images (`np.std(rgb) < 2.0`) with `ImageValidationError("BLANK_IMAGE", ...)` (`HTTP 422`) in `ai-service/app/services/disease_detection_service.py`.
  - Appended an honest low-confidence disclaimer in `limitations` and `message` when `top_score < settings.DISEASE_MIN_CONFIDENCE`.
  - Updated `ai-service/tests/test_disease_detection.py` (which previously sent a solid-gray blank image) to assert `422 BLANK_IMAGE` on the blank image and use a textured image for the `200 COMPLETED` inference check.
- **Verification:** `ai-service/tests/test_disease_validation.py` (3 new tests) + full `pytest ai-service/tests -q` (`71 passed`).

### AI-02 — `DiseaseResearchService` Telemetry Context Key Typo (`FIXED AND TESTED`)
- **Root Cause:** `buildTelemetryContext()` checked `"HUMIDITY"` and `"PH"` instead of canonical `"RELATIVE_HUMIDITY"` and `"SOIL_PH"`.
- **Fix:** Updated both string keys to match canonical measurement names.
- **Verification:** Full `mvnw test` (`438 run, 0 failed`).

### TEST-01 — Windows CRLF Assertion in `CrossFieldHistoryIsolation.test.tsx` (`FIXED AND TESTED`)
- **Root Cause:** Pre-existing test read `useScopedFieldSelection.ts` without normalizing Windows `\r\n` line endings, failing on Windows checkouts.
- **Fix:** Normalized `\r\n` → `\n` in the test assertion.
- **Verification:** Full `pnpm test` (`35/35` files, `200/200` tests passed).
