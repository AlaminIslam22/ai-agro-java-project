# AgroAI — Test Results Report

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Base Commit:** `5299ac7` (`main...origin/main`, changes uncommitted)

## Automated Suites (Executed & Verified)

| Suite | Command | Status | Exit Code | Duration | Summary |
|---|---|---|---:|---:|---|
| **Backend (Maven)** | `.\mvnw.cmd test` (in `backend/`) | **PASS** | `0` | `1m26s` | `Tests run: 438, Failures: 0, Errors: 0, Skipped: 2` (`R2ImageStorageLiveSmokeTest`, opt-in `PerformanceBenchmarkTest`) |
| **Frontend (Vitest)** | `pnpm test` (in `frontend/`) | **PASS** | `0` | `18.39s` | `Test Files: 35 passed (35)`, `Tests: 200 passed (200)` |
| **Frontend (TypeScript + Vite Build)** | `pnpm run build` (`tsc -b && vite build` in `frontend/`) | **PASS** | `0` | `1.66s` | `241 modules transformed`; zero TS errors; dist images reduced `-80.2%` |
| **AI Service (Pytest)** | `ai-service\.venv\Scripts\python.exe -m pytest ai-service/tests -q` | **PASS** | `0` | `13.65s` | `71 passed, 1 warning` (includes 3 new tests in `test_disease_validation.py` and updated `BLANK_IMAGE` assertion in `test_disease_detection.py`) |
| **Backend Controlled Benchmark** | `.\mvnw.cmd test "-Dtest=PerformanceBenchmarkTest" "-Dagroai.perf.bench=true"` | **PASS** | `0` | — | 2.00× (`getFieldIntelligence`), 8.04× (Agri 10-field), 5.53× (Telemetry 10-field), 5.54× (Disease 10-field), 2.02× avg / 2.05× wall (8 concurrent) |

## Key New & Updated Tests Verified
- `backend/src/test/java/com/agroai/security/DefaultFirebaseTokenVerifierUnitTest.java`: mock-token default `false` behavior.
- `backend/src/test/java/com/agroai/controller/ApplicationControllerIntegrationTest.java`: `OBSERVER` denied (`403`), cross-farm access denied (`404`).
- `backend/src/test/java/com/agroai/service/JobServiceTest.java`: updated mock for `farmRepository.findByIds(...)` batch lookup.
- `backend/src/test/java/com/agroai/perf/ConcurrencyAndCacheTest.java`: 8 tests covering virtual-thread concurrency, TTL caching, invalidation, batching, and async disease analysis.
- `ai-service/tests/test_disease_validation.py`: 3 tests covering blank-image rejection (`422 BLANK_IMAGE`), textured-image pass, and low-confidence disclaimer.
- `ai-service/tests/test_disease_detection.py`: asserts `422 BLANK_IMAGE` on solid-gray image and `200 COMPLETED` on textured image.
- `frontend/src/pages/CrossFieldHistoryIsolation.test.tsx`: Windows CRLF normalization fix verified in full Vitest run.

## Not Tested / Blocked by Environment
The following checks were **NOT executed** in this session and must **not** be treated as verified:

| Item | Status | Reason |
|---|---|---|
| Live Cloud Firestore integration & latency | **NOT TESTED** | No live production/staging Firestore test run performed |
| `firestore.rules` emulator / deployed rules test | **NOT TESTED** | Rules edited and reviewed statically; emulator verification not run in this session |
| Cloudflare R2 live smoke test (`R2ImageStorageLiveSmokeTest`) | **SKIPPED** | Requires live R2 credentials/bucket |
| Live FastAPI TFLite production throughput / load test | **NOT TESTED** | Unit/multipart pytest passed locally; no production load test executed |
| Physical ESP32 + FC-28 telemetry round-trip | **NOT TESTED** | Physical device not exercised in this session |
| Live Vercel edge header & deployed `VITE_API_BASE_URL` check | **NOT TESTED** | Changes are uncommitted and not yet deployed |
