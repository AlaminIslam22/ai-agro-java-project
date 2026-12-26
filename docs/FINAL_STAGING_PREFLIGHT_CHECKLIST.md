# AgroAI — Final Staging Preflight Checklist

**Date:** 2026-12-24  
**Decision:** **CONDITIONAL GO** *(for Controlled Staging once blockers below are cleared)* | **NO-GO** *(for Public Production)*  
**Safety Rules:** No commits, no pushes, no deploys, no secret printing, no production changes performed.

---

## 1. Locally Verified (`PASS`)
- [x] Full backend regression (`.\mvnw.cmd test`): **`444` run, `0` failed, `0` errors, `2` skipped** (`1m03s`, exit `0`).
- [x] Frontend unit tests (`pnpm --dir frontend test`): **`35/35` files, `200/200` tests** (`12.03s`, exit `0`).
- [x] Frontend production build (`pnpm --dir frontend run build`): **`249` modules, zero TS errors** (`1.48s`, exit `0`).
- [x] All 5 independent audit fixes verified (`AUDIT-HIGH-01`, `AUDIT-HIGH-02`, `AUDIT-MED-01`, `AUDIT-MED-02`, `AUDIT-MED-03`).
- [x] `application-prod.yml`: `allow-mock-tokens: false`, `AGROAI_ALLOWED_ORIGINS` bound (matching `backend/.env.example`), `show-details: when-authorized`.
- [x] `frontend/vercel.json`: empty `VITE_API_BASE_URL` override removed; immutable `/assets/*` caching; `no-cache` on `/` and `/index.html`.

## 2. Emulator Verified (`PASS`)
- [x] Firestore security rules (`firebase emulators:exec --only firestore --project demo-agroai "pnpm --dir frontend run test:rules"`): **`32/32` passed** (`19.63s`, exit `0`).
- [x] `[RULE-31]`: `OWNER`/`MANAGER`/applicant allowed on applicant PII; `OBSERVER`/revoked `MANAGER`/stranger denied.
- [x] `[RULE-32]`: `asset_catalog` authenticated read-only; all operational/audit collections (`asset_orders`, `asset_order_history`, `asset_confirmations`, `field_costs`, `field_cost_history`, `annual_farm_audits`) deny all direct client reads and writes.

## 3. Blocked by Missing Configuration or Authorization
- [ ] Secret rotation confirmed (Firebase Admin SDK key, Cloudflare R2 token, `AGROAI_AI_SERVICE_KEY`, IoT device keys, Wi-Fi passphrase).
- [ ] Staging URLs confirmed: `<STAGING_FIREBASE_PROJECT_ID>`, `<STAGING_VERCEL_PREVIEW_ORIGIN>`, `<STAGING_BACKEND_URL>`, `<STAGING_AI_SERVICE_URL>`.
- [ ] Explicit authorization granted to deploy staging services and run `firebase deploy --only firestore:rules --project <STAGING_FIREBASE_PROJECT_ID>`.

## 4. Staging Required (10 Live Test Cases — Not Yet Executed)
1. **Vercel Preview → Spring Boot Backend:** `/actuator/health` returns `200 UP`, CORS allows exact preview origin, gzip active, zero `localhost` requests, HTML/API responses not incorrectly cached.
2. **Backend → Staging Cloud Firestore:** Real farm/field/order/cost persistence works; cross-farm/cross-field access rejected (`404`/`403`).
3. **Backend → Cloudflare R2:** Leaf image upload succeeds (`200/201`, not `503`), private object stored, authenticated proxy download works.
4. **Backend → FastAPI:** Backend AI availability check succeeds with rotated `AGROAI_AI_SERVICE_KEY`; unauthenticated direct call rejected (`401/403`).
5. **ESP32 → Telemetry API** *(Hardware required)*: Physical ESP32 + FC-28 POST persists strictly to assigned field; Normal Field / other fields unaffected; unassigned device key rejected.
6. **Disease Analysis → Result Retrieval:** Blank image → `422 BLANK_IMAGE`; real/textured leaf → `200 COMPLETED` (or `202` + poll if `async=true`) with honest low-confidence disclaimer when score `< 0.45`.
7. **Authentication & Farm-Role Authorization:** Mock tokens rejected (`401`); `OBSERVER` denied (`403` API / permission-denied Firestore) on PII, asset writes, cost writes, and audit finalization.
8. **Asset Supply → Partial Delivery → Farmer Confirmation:** Two-wave partial supply enforced within approved qty; `SENT` does not auto-mark `RECEIVED`; farmer confirms `RECEIVED` / `NOT_RECEIVED` (note req) / `RETURNED` (note req); cumulative confirmations capped at supplied qty.
9. **Field Costs → Annual Audit Aggregation:** `BDT` decimal entries aggregate accurately across fields; non-`BDT` rejected; soft-deleted costs excluded; `CANCELLED`/`REJECTED` orders excluded from supplied/received/not-received/outstanding.
10. **Finalized Audit → Amendment → Historical Version Verification:** Finalized v1 snapshot remains immutable after new cost additions; amendment creates v2 referencing `previousAuditId` while preserving v1 intact.

## 5. Hardware Required
- [ ] Physical ESP32 + FC-28 soil-moisture sensor connected to staging Wi-Fi/endpoint (Test Case 5 above).
