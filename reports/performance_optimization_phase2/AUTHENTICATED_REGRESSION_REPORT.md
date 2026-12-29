# AgroAI Phase 2 — Authenticated Regression Report

- **Date:** 2026-12-29
- **Backend Health Check:** `Invoke-WebRequest http://127.0.0.1:8080/actuator/health` → **`BACKEND_DOWN: Unable to connect to the remote server`**
- **Rule Honored:** No mock data or fake responses were used to claim integration success.

## Status Breakdown

| Test Area | Status | Evidence / Reason |
|---|---|---|
| Unauthenticated `/dashboard` → `/login` redirect | **VERIFIED** | Chromium navigated to `http://127.0.0.1:4174/dashboard` and cleanly redirected to `/login` (`protectedRedirectOk: true`) |
| Unauthenticated `/farmer/dashboard` → `/login` redirect | **VERIFIED** | Chromium navigated to `http://127.0.0.1:4174/farmer/dashboard` and cleanly redirected to `/login` (`farmerRedirectOk: true`) |
| Protected-route client tests (`roleRouting.test.ts`, `RegistrationRoleFlow.test.tsx`) | **VERIFIED** | Passed in Phase 1 `pnpm --dir frontend test` (`38/38` files, `218/218` tests) |
| Firebase client unit contract (`firebase.test.ts`) | **VERIFIED** | Passed (`6/6` tests; all exports and `analyticsPromise` preserved) |
| Field isolation & IoT panel unit tests (`AddFieldPage`, `CrossFieldHistoryIsolation`, `RiceAssignmentIsolation`, `IoTDeviceConnectionPanel`, `FieldDemoTelemetryPanel`, `FieldHistoryDashboard`) | **VERIFIED** | Passed in Phase 1 Vitest suite |
| Live login & logout with Firebase Auth + Spring Boot | **BLOCKED** | Spring Boot backend (`127.0.0.1:8080`) is offline after server restart |
| Auth persistence after browser refresh (live session) | **BLOCKED** | Requires active authenticated backend session |
| Role-based access (`OWNER` / `MANAGER` / `FARMER`) live | **BLOCKED** | Requires live backend API |
| Authenticated dashboard, farm, field switching, IoT telemetry & AI upload | **BLOCKED** | Backend offline; `http://localhost:8080/api/v1/public/farms` returned `ERR_CONNECTION_REFUSED` in Chromium |
| Backend Maven suite & Firestore rules emulator | **NOT TESTED** | No backend or `firestore.rules` files were changed |

## Recommendation

Before deploying to production, start the Spring Boot backend (`backend\run-local.ps1`) and perform one quick live browser smoke test covering login → `/dashboard` → farm/field switch → IoT telemetry panel → logout.
