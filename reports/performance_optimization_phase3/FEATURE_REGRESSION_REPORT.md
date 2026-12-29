# AgroAI Phase 3 — Feature Regression Report

- **Date:** 2026-12-29
- **Data Mode:** `PRODUCTION` (`demoInputsEnabledForAi: false`, confirmed via `/api/v1/health/data-mode`)

## Feature Status Breakdown

| Feature | Unit / Build Status | Live Runtime Status | Notes |
|---|---|---|---|
| Landing Page (`/`) | **VERIFIED** | **VERIFIED** | Rendered cleanly, `0` JS errors, `FCP 1040 ms` |
| Explore Farms (`/explore` / `GET /api/v1/public/farms`) | **VERIFIED** | **FAILED (Infra)** | Backend returned HTTP `503` due to missing `public_farms` composite index in `agroai-production-v2` |
| Jobs Marketplace (`/jobs`) | **VERIFIED** | **BLOCKED** | Preview origin `127.0.0.1:4174` blocked by backend CORS allowlist |
| Main Owner Dashboard (`/dashboard`) | **VERIFIED** (unit) | **BLOCKED** | Requires live authenticated session |
| Farmer Dashboard (`/farmer/dashboard`) | **VERIFIED** (unit) | **BLOCKED** | Requires live authenticated session |
| Farm Management | **VERIFIED** (`farmService.test.ts` 12/12) | **BLOCKED** | Requires live authenticated session |
| Field Management & IoT Field option | **VERIFIED** (`AddFieldPage.test.tsx` 3/3, `fieldService.test.ts` 7/7) | **BLOCKED** | Requires live authenticated session |
| Field Selection & Cross-Field Isolation | **VERIFIED** (`CrossFieldHistoryIsolation` 6/6, `RiceAssignmentIsolation` 4/4) | **BLOCKED** | Requires live authenticated session |
| Monitoring & IoT Telemetry Panels | **VERIFIED** (`monitoringService.test.ts` 23/23, `IoTDeviceConnectionPanel` 3/3, `FieldDemoTelemetryPanel` 2/2) | **BLOCKED** | Requires live authenticated session + registered ESP32 in `agroai-production-v2` |
| AI Disease Detection & Predictions | **VERIFIED** (`DiseaseDetectionCard` 10/10, `LeafDiseaseProcessingCard` 3/3) | **BLOCKED** | FastAPI service (port `8000`) is not running |
| Forms, Asset Supply, Payments, Notifications | **VERIFIED** (unit tests passing) | **BLOCKED** | Requires live authenticated session |
| Unauthenticated Protected Route Guards | **VERIFIED** | **VERIFIED** | `/dashboard` and `/farmer/dashboard` redirected to `/login` |

## Frontend Verification Suites Executed in Phase 3

- `pnpm --dir frontend test` → **PASS** (`38/38` files, `218/218` tests, `11.30 s`)
- `pnpm --dir frontend run build` → **PASS** (`tsc -b && vite build`, `254` modules, `891 ms`)
