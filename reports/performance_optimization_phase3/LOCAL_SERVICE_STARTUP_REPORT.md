# AgroAI Phase 3 — Local Service Startup Report

- **Date:** 2026-12-29
- **Repository:** `D:\agro-ai-java-project` (branch `main`, HEAD `56caf28` + preserved Phase 1 uncommitted changes)

## 1. Service Status Matrix

| Service | Port | Command / Source | Status | Evidence |
|---|---:|---|---|---|
| React / Vite dev server | `5173` | Already running (`PID 21020`, `::1:5173`) | **ALREADY UP** | `Get-NetTCPConnection -LocalPort 8080,5173,8000` |
| Spring Boot backend | `8080` | `backend\run-local.ps1` | **STARTED & UP** | Started in `5.922 s`; `Tomcat started on port 8080` |
| Production preview (`vite preview`) | `4174` | `vite preview --port 4174 --host 127.0.0.1` | **STARTED FOR TEST** | Used for Chromium smoke test |
| FastAPI AI service | `8000` | Not started | **DOWN / NOT RUNNING** | Port `8000` not listening |

## 2. Live Backend Health Probes (Exact HTTP Results)

| Endpoint | HTTP Status | Result |
|---|---:|---|
| `GET http://127.0.0.1:8080/actuator/health` | **200** | `{"status":"UP"}` |
| `GET http://127.0.0.1:8080/api/v1/health` | **200** | `{"service":"agroai-backend","status":"UP"}` |
| `GET http://127.0.0.1:8080/api/v1/health/firebase` | **200** | `sdkInitialized: true`, `projectId: "agr***v2"`, `firestoreStatus: "INITIALIZED"` |
| `GET http://127.0.0.1:8080/api/v1/health/data-mode` | **200** | `dataMode: "PRODUCTION"`, `demoInputsEnabledForAi: false`, `physicalSensors: ["FC-28","DHT11"]` |
| `GET http://127.0.0.1:8080/api/v1/public/farms` | **503** | **FAILED_PRECONDITION** — missing Firestore composite index on `public_farms` (`status`, `visibility`, `registeredAt`, `__name__`) |
| `GET http://127.0.0.1:8080/api/v1/users/me` (no token) | **401** | Rejected as expected |
| `GET http://127.0.0.1:8080/api/v1/users/me` (invalid Bearer token) | **401** | Rejected as expected (`code=INVALID_ID_TOKEN`) |

## 3. Configuration & Blockers Found

1. **Missing Firestore composite indexes in `agroai-production-v2`:**
   - `public_farms` query fails with `FAILED_PRECONDITION` → HTTP `503`.
   - `notification_outbox` background scheduler logs `FAILED_PRECONDITION` (same root cause: `firestore.indexes.json` has not yet been deployed to `agroai-production-v2`).
2. **CORS on preview port `4174`:** `http://127.0.0.1:4174` is not in the backend's local CORS allowlist (only dev origins such as `:5173` are allowed), causing browser `ERR_FAILED` CORS blocks when testing `vite preview` directly against `http://localhost:8080`.
3. **Secret file presence:** `D:\agroai-secrets\agroai-production-v2-service-account.json` confirmed present (`True`). No secret contents or tokens were read or printed.
