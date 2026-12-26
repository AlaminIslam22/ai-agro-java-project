# AgroAI — Asset Supply, Field Costs & Annual Audit Test Results

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Base Commit:** `5299ac7` (`main...origin/main`, changes uncommitted — no commits, pushes, or deployments performed)

## Executed Automated & Emulator Suites

| Suite | Environment | Command | Exit Code | Duration | Exact Result |
|---|---|---|---:|---:|---|
| **Backend Maven Suite** | Local (Offline/Mock + In-Memory Repos) | `.\mvnw.cmd test` (in `backend/`) | `0` | `1m27s` | **`Tests run: 443, Failures: 0, Errors: 0, Skipped: 2`** *(includes 5 new tests in `AssetSupplyAndCostAndAuditTest`; skipped: `R2ImageStorageLiveSmokeTest`, opt-in `PerformanceBenchmarkTest`)* |
| **Frontend Unit Tests** | Local (Vitest) | `pnpm --dir frontend test` | `0` | `19.69s` | **`Test Files: 35 passed (35), Tests: 200 passed (200)`** |
| **Frontend Production Build** | Local (TS + Vite) | `pnpm --dir frontend run build` | `0` | `0.98s` | **`249 modules transformed`, zero TS errors** |
| **Firestore Security Rules** | Local Firebase Emulator | `firebase emulators:exec --only firestore --project demo-agroai "pnpm --dir frontend run test:rules"` | `0` | `24.66s` | **`Test Files: 1 passed (1), Tests: 32 passed (32)`** *(includes `[RULE-31]` & `[RULE-32]`)* |

## New Tests Verified
1. **`AssetSupplyAndCostAndAuditTest` (5/5 passed):**
   - `catalogContainsAllNineCategoriesAndSupportsSearch`
   - `orderCreationIsIdempotentNotifiesOwnerAndIsolatesFields`
   - `ownerSupplyLifecycleAndFarmerConfirmationPreserveDistinction`
   - `fieldCostsUseExactDecimalsEnforceObserverDenyAndSoftDelete`
   - `annualAuditGeneratesSnapshotFinalizesAndCreatesVersionedAmendment`
2. **`firestore.rules.test.ts` (`[RULE-32]` passed):**
   - `asset_catalog`: authenticated read allowed, unauthenticated read denied, client write denied.
   - `asset_orders`, `asset_order_history`, `asset_confirmations`, `field_costs`, `field_cost_history`, `annual_farm_audits`: direct client reads & writes strictly denied for Owner, Farmer, and strangers (backend API only).

## Not Tested (Live Environments)
- Live Cloud Firestore persistence & latency
- Live Staging / Production deployment & browser E2E against running Spring Boot backend
- Physical ESP32 hardware telemetry
- Live Cloudflare R2 image uploads
- Dedicated frontend Vitest component tests for the 5 newly created pages (type-checked & bundled via `tsc -b && vite build`, no runtime E2E executed yet)

## Known Limitations
1. Dedicated UI reference screenshots for the secondary pages (Catalog, Orders, Owner Requests, Field Costs, Annual Audit) were not present in `docs/ui-reference/`; all pages inherit the visual style of `AgroAI Field Dashboard Interface-2.png`.
2. Catalog items use rich Material Symbols icons and category-tinted cards rather than 95+ individual stock photos (avoids broken/misleading images and keeps bundle size small).
3. Annual farm audit reporting period currently uses `CALENDAR_YEAR_UTC`; configurable per-farm custom fiscal year boundaries can be added as a future enhancement.
