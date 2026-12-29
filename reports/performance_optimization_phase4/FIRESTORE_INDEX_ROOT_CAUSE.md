# AgroAI Phase 4 — Firestore Index Root Cause

- **Date:** 2026-12-29
- **Target Firebase Project:** `agroai-production-v2` (configured in `.firebaserc` as `default` and `production`)
- **Finding:** **The required composite indexes are NOT missing from `firestore.indexes.json` — they are undeployed in `agroai-production-v2`.**

## 1. Exact Backend Queries Responsible

### A. `public_farms` → HTTP `503` on `GET /api/v1/public/farms`
- **Source:** `backend/src/main/java/com/agroai/repository/FirestoreFarmRepository.java` lines `446–462`
- **Query:**
  - `.collection("public_farms")`
  - `.whereEqualTo("status", "ACTIVE")`
  - `.whereEqualTo("visibility", "PUBLIC")`
  - Optional: `division` (`==`), `district` (`==`), `activeCropTypes` (`array-contains`)
  - `.orderBy("registeredAt", DESCENDING)`
- **Exact Runtime Error (from Phase 3 live Spring Boot log):**
  - `FAILED_PRECONDITION: The query requires an index` on `public_farms` (`status ASC`, `visibility ASC`, `registeredAt DESC`, `__name__ DESC`)
  - Translated by `GlobalExceptionHandler` to **HTTP `503 Service Unavailable`**.

### B. `notification_outbox` → Repeated Scheduler Warnings
- **Source:** `backend/src/main/java/com/agroai/repository/FirestoreNotificationOutboxRepository.java` lines `111–116`
- **Query:**
  - `.collection("notification_outbox")`
  - `.whereEqualTo("status", "PENDING")`
  - `.whereLessThanOrEqualTo("nextAttemptAtEpochMs", nowEpochMs)`
  - `.orderBy("nextAttemptAtEpochMs", ASCENDING)`
- **Exact Runtime Error (from Phase 3 live Spring Boot log):**
  - `FAILED_PRECONDITION: The query requires an index` on `notification_outbox` (`status ASC`, `nextAttemptAtEpochMs ASC`, `__name__ ASC`)

## 2. Root Cause & Impact

- Both indexes (plus all 7 filtered `public_farms` combinations) **already exist** in the repository's `firestore.indexes.json` with exact matching field paths and sort directions.
- They have **not been deployed** to `agroai-production-v2` because the currently authenticated Firebase CLI account (`suyabamin01@gmail.com`) lacks IAM permissions on `agroai-production-v2`.
- **Impact:** Public farm listing (`/explore`, `GET /api/v1/public/farms`) fails closed with HTTP `503`, and the notification outbox scheduler logs `FAILED_PRECONDITION` every cycle.
