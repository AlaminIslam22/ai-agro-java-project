# AgroAI — Java 21 Multithreading & Backend Performance Optimization Plan

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Verified Baseline HEAD:** `5299ac7` (`main...origin/main`, clean working tree)  
**Java / Spring Boot:** Eclipse Temurin OpenJDK `21.0.13` LTS / Spring Boot `3.3.6`  
**AI Service:** Python `3.12` / FastAPI / TFLite (`ai_edge_litert`)  

---

## 1. Executive Audit Summary

All **22 Spring Boot controllers**, **26 services**, **14 Firestore/in-memory repositories**, **4 config classes**, security filters/evaluators, and the **FastAPI AI service** (`ai-service/app/`) were audited directly against source code.

> **Correction against older audit (`docs/diagnostics/03_SPRING_BOOT_STABILITY_AUDIT.md`, 2026-11-29):**  
> Several issues flagged in the older audit have already been fixed on `5299ac7` and are NOT re-reported as open defects:
> - `DiseaseResearchService` already uses a bounded `ThreadPoolExecutor(2, 2, ArrayBlockingQueue<>(16))` with a `@PreDestroy` shutdown hook.
> - `AiInferenceClient` already separates `restTemplate` (20 s), `researchTemplate` (110 s), and `availabilityTemplate` (5 s), and caches `availability()` for 15 s.
> - `FirestoreFieldMonitoringRepository.createWithActivity` / `updateWithActivity` no longer synchronize across live Firestore network commits (only the in-memory fallback map is synchronized).

### Key Confirmed Performance Bottlenecks

| # | Area | Exact Location | Issue | Risk / Impact | Planned Fix |
|---|---|---|---|---|---|
| 1 | Blocking Firestore futures | Across 13 repositories + `AssignmentLifecycleService` (**67 occurrences** of `.get().get()`, only 1 with timeout) | Unbounded synchronous waits on Firestore RPCs; no timeout on `firestorePage`, `findById`, queries | Hung RPCs block threads indefinitely | Add explicit timeouts on `FirestoreFieldMonitoringRepository.firestorePage()` and batch reads; enable Java 21 Virtual Threads |
| 2 | Zero Firestore batch reads (`getAll`) | `FirestoreFarmRepository.findByIds`, `FirestoreFieldRepository`, `FieldAssignmentService`, `FarmerWorkspaceController`, `JobService` | `findByIds` loops calling `findById()` sequentially; listings resolve related `Field`/`Farm` documents one-by-one (**N+1**) | Linear latency `N × RTT` and unnecessary RPC overhead | Implement chunked `db.getAll(DocumentReference...)` (max 100/chunk) in `FirestoreFarmRepository` & `FirestoreFieldRepository`; use batch reads in `FarmerWorkspaceController`, `FieldAssignmentService`, `JobService` |
| 3 | Sequential independent I/O in Field Intelligence | `AgriculturalAnalysisService.getFieldIntelligence()` | Runs 4 independent reads sequentially: `ai_analysis_results`, `soil_telemetry`, `aiClient.availability()`, `irrigation_plans` | Latency = sum of all 4 calls instead of `max` | Fan out with bounded `CompletableFuture` + explicit timeouts + MDC `requestId` propagation after authorization succeeds |
| 4 | Sequential per-field farm aggregation (N+1) | `AgriculturalAnalysisService.getLatestForFarm()`, `DiseaseAnalysisService.getLatestForFarm()`, `DiseaseAnalysisService.listForFarm()`, `SoilTelemetryService.latestForFarm()` | Loops sequentially over every active field calling `authorization.requireReadAccess` + `repository.page(...)` | Linear latency growth with field count per farm | Parallelize per-field fetches using bounded `CompletableFuture` executor (capped concurrency) preserving exact authorization & deterministic ordering |
| 5 | Redundant auth/entity lookup | `IrrigationPlanningService.create()` | Calls `authorization.requireReadAccess` after `authorization.requireWriteAccess` already returned the same `Field` | Extra Firestore read round-trip | Reuse the `Field` returned by `requireWriteAccess` |
| 6 | Singleton monitor lock on I/O | `FirestoreFieldMonitoringRepository.deleteWithActivity()` | Method-level `synchronized` held across live Firestore `WriteBatch.commit().get()` network I/O | Serializes all deletes across all farms/fields | Move synchronization strictly to the in-memory fallback branch |
| 7 | Java 21 Virtual Threads unused | `backend/src/main/resources/application.yml`, `AsyncConfig.java` | No `spring.threads.virtual.enabled: true`; `analysisTaskExecutor` lacks graceful shutdown settings | Platform thread blocking during I/O waits; abrupt task cancellation on restart | Enable `spring.threads.virtual.enabled: true`; add graceful shutdown to `analysisTaskExecutor`; add bounded `ioTaskExecutor` |
| 8 | Repeated hot-path Firestore reads (no entity cache) | `FarmMembershipRepository`, `FirestoreFarmRepository`, `FirestoreFieldRepository`, `FirestoreNotificationRepository`, `AiInferenceClient` | Every authenticated request re-reads farm/field/membership docs; unread count polls re-read notifications; `AiInferenceClient.availability()` lacks single-flight coalescing on expiry | High Firestore read bill & latency spikes; thundering herd on AI probe expiry | Add bounded, TTL, strictly scoped `ScopedTtlCache` (zero new external deps, hit/miss/eviction metrics, write-through invalidation on every mutation) for `Farm`, `Field`, `FarmMembership`, `unreadCount`; add single-flight lock in `AiInferenceClient.availability()` |
| 9 | Synchronous image disease inference | `DiseaseAnalysisService.submit()`, `FieldMonitoringController.requestDiseaseAnalysis()` | Blocks HTTP worker thread during storage read + FastAPI inference (up to 20 s) | Thread contention during bursts | Add optional `async=true` mode returning HTTP `202 Accepted` with real persisted `analysisId` and `PENDING` status (idempotent, polls existing `GET` endpoint); keep default `async=false` (`201 Created`) for full backward compatibility |
| 10 | Python AI inference serialization | `ai-service/app/services/disease_detection_service.py` (`self._lock`, line 107 & 207) | Single `threading.Lock` wraps TFLite `set_tensor` / `invoke` / `get_tensor` because `Interpreter` is not thread-safe | **Java multithreading cannot increase Python TFLite throughput** | Documented explicitly; scaling requires multi-worker processes or an interpreter pool in Python |
| 11 | Typo in research telemetry context | `DiseaseResearchService.buildTelemetryContext()` (lines 365–366) | Checks `"HUMIDITY"` and `"PH"` instead of canonical `"RELATIVE_HUMIDITY"` and `"SOIL_PH"` | Research context omits humidity and pH | Noted as out-of-scope functional bug / recommended follow-up |

### Key Confirmed Security Issues (Fixed First)

| # | Severity | Location | Issue | Fix |
|---|---|---|---|---|
| S1 | **CRITICAL** | `backend/src/main/resources/application.yml` line 27 | `agroai.security.allow-mock-tokens` defaults to `true` (`${AGROAI_ALLOW_MOCK_TOKENS:true}`) — allows forged `mock.jwt.token.*` tokens if env var is omitted in deployment | Change default to `false` (`${AGROAI_ALLOW_MOCK_TOKENS:false}`) |
| S2 | **HIGH** | `JobApplicationService.verifyApplicantOrFarmMember()` | Permits any active farm member — including read-only `OBSERVER` — to read applicant PII (`applicantEmail`, `applicantPhone`, `expectedSalary`, `coverLetter`), application history, and private messages | Restrict to applicant OR active `OWNER`/`MANAGER` only |
| S3 | **HIGH** | `RecruitmentController.getApplication()` | Does not verify that the requested `applicationId` belongs to the path `{farmId}` | Add `getApplicationByIdForFarm(farmId, applicationId, user)` verifying `farmId.equals(app.getFarmId())` |

---

## 2. Concurrency & Safety Rules

1. **Authorization first:** Every `CompletableFuture` fan-out runs server-side authorization checks before or inside each task; no cache key omits scope (`farmId`, `fieldId`, or `uid`).
2. **Bounded parallelism:** Use a semaphore-capped virtual-thread/bounded executor (`ConcurrentIo`, default max concurrency `16`, timeout `10s`) — never submit unbounded parallel Firestore/AI tasks.
3. **Context propagation:** Propagate SLF4J MDC (`requestId`) across async boundaries and clear it in `finally`.
4. **No shared mutable state:** Collect parallel task results into isolated return values and merge into `LinkedHashMap` in original order on the calling thread.
5. **Fail-safe cancellation & timeouts:** Every `CompletableFuture.allOf` / `get(timeout, unit)` enforces an explicit timeout and cancels pending futures on failure/timeout.
6. **In-transaction reads uncached:** Cache is NEVER consulted inside Firestore transactions (`*InTransaction`), and every mutating repository method (`save`, `update`, `delete`, `markAsRead`, `markAllAsRead`) invalidates affected keys immediately.
7. **Preservation:** Zero changes to protected frontend fetchers (`apiClient.ts`, `monitoringService.ts`, etc.), zero breaking API contract changes, zero fake progress or mock inference outputs.

---

## 3. Rollout Phases

1. **Phase 1 (Complete):** Full audit of controllers, services, repositories, security, AI service locking, and frontend config.
2. **Phase 2:** Record baseline automated tests, frontend build, and JVM micro-benchmark latency/throughput (`reports/PERFORMANCE_BASELINE.md`).
3. **Phase 3 (Security):** Fix S1 (`allow-mock-tokens` default `false`), S2 (applicant PII restricted from `OBSERVER`), S3 (`farmId` scope enforcement on `RecruitmentController.getApplication`). Add security regression tests.
4. **Phase 4 (Java 21 Concurrency & Batching):**
   - Enable `spring.threads.virtual.enabled: true` and graceful shutdown on `analysisTaskExecutor`.
   - Add `ConcurrentIo` bounded parallel helper with timeouts and MDC propagation.
   - Add batched `db.getAll(...)` reads in `FirestoreFarmRepository` and `FirestoreFieldRepository`, and wire into `FarmerWorkspaceController`, `FieldAssignmentService`, and `JobService`.
   - Remove blocking `synchronized` on `FirestoreFieldMonitoringRepository.deleteWithActivity` and add query timeouts.
   - Parallelize `getFieldIntelligence`, `getLatestForFarm` (Agri & Disease), `listForFarm` (Disease), and `latestForFarm` (Telemetry).
   - Remove redundant read in `IrrigationPlanningService.create`.
5. **Phase 5 (Caching):**
   - Add bounded, TTL-expiring, metrics-enabled `ScopedTtlCache` (no external download dependency) and `CacheProperties`.
   - Cache `Farm`, `Field`, `FarmMembership`, and notification `unreadCount` with write-through invalidation.
   - Add single-flight coalescing + hit/miss metrics to `AiInferenceClient.availability()`.
6. **Phase 6 (Optional Async Disease Inference):**
   - Add `async=false` default param to `DiseaseAnalysisService.submit()` and `FieldMonitoringController.requestDiseaseAnalysis()` returning `202 Accepted` with persisted `PENDING` record on `async=true`.
7. **Phase 7 (Testing & Measurement):**
   - Add concurrency, isolation, cache invalidation, timeout, duplicate-prevention, and security tests.
   - Re-run full backend test suite, frontend build, and identical benchmark workload (`reports/PERFORMANCE_AFTER_OPTIMIZATION.md`).

---

## 4. Separate Frontend & Infrastructure Optimization Recommendations (Not Mixed Into Backend Changes)

The following items were verified during audit and are intentionally kept separate from backend concurrency commits:

| Area | Current State Observed | Recommendation |
|---|---|---|
| **Vercel / CDN cache headers** | `frontend/vercel.json` sets `Cache-Control: no-cache, no-store, must-revalidate` for `/(.*)` — prevents caching even immutable hashed Vite assets (`/assets/*.js`, images) | Set `public, max-age=31536000, immutable` for `/assets/(.*)` and keep `no-cache` only for `/index.html` |
| **Tailwind CSS CDN** | `frontend/index.html:35` loads `<script src="https://cdn.tailwindcss.com"></script>` (runtime JIT compiler in browser, render-blocking external script) | Migrate to build-time Tailwind CSS (`@tailwindcss/vite` or PostCSS) to eliminate ~100–300 KB runtime JS and FOUC |
| **Image optimization (WebP/AVIF)** | Static assets in build include large JPEGs (`aerial-crop-field` ~1.43 MB, `paddy-harvest` ~860 KB, `hero-agriculture` ~826 KB, `disease-leaf-scan` ~798 KB) | Convert static hero/banner images to WebP/AVIF with responsive `srcset`, `width`/`height`, and `loading="lazy"` for below-the-fold images |
| **Lazy loading** | 66 of 71 pages in `frontend/src/App.tsx` already use `React.lazy` | Ensure the remaining 5 pages/heavy components are lazy-loaded only if non-critical for LCP |
| **Firebase bundle optimization** | `vendor-firebase` chunk is ~519 kB (157 kB gzip) in Vite build | Defer Firebase Analytics (`getAnalytics`) and non-critical Firestore imports via dynamic `import()`; ensure tree-shaken modular imports |
| **API polling reduction** | Multiple `window.setInterval` loops: `IoTDeviceConnectionPanel` (20s), `useNotifications`, `DashboardPage` (2 loops), `FarmerFieldDetailsPage` (2 loops), `FieldDetailsPage` | Pause polling when `document.hidden === true`, back off exponentially on unchanged responses/errors, share notification unread state via context/event, and move toward SSE/Firestore listeners for live IoT |
| **HTTP response compression** | `server.compression.enabled` is not configured in `application.yml` | Enable `server.compression.enabled: true` (`min-response-size: 1024`, JSON/text MIME types) in production deployment config or reverse proxy (Nginx/Cloudflare/Railway) |
| **JVM memory tuning** | `spring-boot-maven-plugin` sets `-Xmx1024m`; container/prod deployments need explicit limits | Set `-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC` in production Dockerfile/runtime |
| **Python AI throughput** | `DiseaseDetectionService` serializes TFLite inference behind a single `threading.Lock`; `crop_disease_model.tflite` is ~15.76 MB | Run multiple Uvicorn/Gunicorn worker processes or a bounded pool of TFLite interpreters (sized to CPU cores & RAM) rather than increasing Java threads |
| **Firestore composite indexes** | `agroai.notifications.indexed-queries.enabled` defaults to `false`; `FirestoreFieldMonitoringRepository` falls back to unindexed in-memory sort when index is missing | Deploy Firestore composite indexes from `firestore.indexes.json` and enable `AGROAI_NOTIFICATIONS_INDEXED_QUERIES=true` to eliminate fallback full-collection reads |
