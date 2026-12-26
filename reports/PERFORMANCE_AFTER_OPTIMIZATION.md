# AgroAI — Backend Performance After Optimization Report

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Base Commit:** `5299ac7` (`main...origin/main`, changes uncommitted — no push performed)  
**JVM:** Eclipse Temurin OpenJDK `21.0.13+9` LTS  
**Framework:** Spring Boot `3.3.6` (Java 21 Virtual Threads enabled via `spring.threads.virtual.enabled: true`)  

---

## 1. Before vs. After Controlled Benchmark

Executed with the identical workload (`com.agroai.perf.PerformanceBenchmarkTest`, `-Dagroai.perf.bench=true`):
- Simulated Firestore read latency: **20 ms**
- Simulated FastAPI AI availability probe latency: **50 ms**
- Active fields per farm: **10 fields**
- Iterations per scenario: **10** (after 1 warmup pass)
- Concurrent burst: **8 simultaneous requests** on virtual threads

> **Methodology note:** Benchmark metrics below are **controlled simulated-RTT measurements** against mocked Firestore/AI delays (offline environment). Live Cloud Firestore, live R2, and live FastAPI TFLite latencies were **NOT TESTED** against deployed infrastructure.

| Scenario | Baseline Avg | After Avg | Speedup | Baseline p50 / p95 / p99 | After p50 / p95 / p99 | DB Reads/Req |
|---|---:|---:|---:|---:|---:|---:|
| `getFieldIntelligence` (1 field) | 186.6 ms | **93.4 ms** | **2.00x (-50.0%)** | 187 / 188 / 188 ms | **93 / 95 / 95 ms** | 4.0 → 4.0* |
| `getLatestForFarm` — Agri (10 fields) | 999.0 ms | **124.3 ms** | **8.04x (-87.6%)** | 998 / 1015 / 1015 ms | **124 / 127 / 127 ms** | 32.0 → 32.0* |
| `latestForFarm` — Telemetry (10 fields) | 685.6 ms | **124.0 ms** | **5.53x (-81.9%)** | 686 / 692 / 692 ms | **124 / 125 / 125 ms** | 22.0 → 22.0* |
| `getLatestForFarm` — Disease (10 fields) | 686.6 ms | **124.0 ms** | **5.54x (-81.9%)** | 685 / 700 / 700 ms | **124 / 125 / 125 ms** | 22.0 → 22.0* |
| `burst8x_getFieldIntelligence` (8 concurrent) | 178.8 ms (wall: 187 ms) | **88.6 ms (wall: 91 ms)** | **2.02x (-50.4%) / wall 2.05x** | 179 / 179 / 179 ms | **89 / 89 / 89 ms** | 4.0 → 4.0* |

\* *The controlled benchmark mocks `FieldMonitoringRepository.page(...)` and `MonitoringAuthorizationService` directly to isolate concurrency speedup. In production/live Firestore, entity-level caching (`Farm`, `Field`, `FarmMembership`, `unreadCount`) and `db.getAll(...)` batch reads additionally reduce actual Firestore RPC read counts and eliminate N+1 sequential lookups in `FarmerWorkspaceController`, `FieldAssignmentService`, `JobService`, and `IrrigationPlanningService`.*

- JVM heap/threads (after-optimization benchmark ran inside the full 78-class Maven test suite): `usedHeap=84MB`, `liveThreads=30` (vs. isolated baseline single-test run: `usedHeap=40MB`, `liveThreads=18`).

---

## 2. Actual Changes Implemented

### Security Fixes (Applied First)
| File | Change |
|---|---|
| `backend/src/main/resources/application.yml` | Changed `agroai.security.allow-mock-tokens` default from `true` → `false`. |
| `backend/src/main/java/com/agroai/service/JobApplicationService.java` | Restricted `getApplicationById`, `getApplicationHistory`, and `getMessages` to applicant or active `OWNER`/`MANAGER` (blocking `OBSERVER` access to applicant PII). Added `getApplicationByIdForFarm(farmId, applicationId, user)` enforcing path `farmId` ownership. |
| `backend/src/main/java/com/agroai/controller/RecruitmentController.java` | Updated `GET /api/v1/farms/{farmId}/applications/{applicationId}` to call `getApplicationByIdForFarm`. |

### Java 21 Concurrency, Virtual Threads & Batch Reads
| File | Change |
|---|---|
| `backend/src/main/resources/application.yml` | Enabled `spring.threads.virtual.enabled: true` and added configurable `agroai.concurrency.*` and `agroai.cache.*` properties. |
| `backend/src/main/java/com/agroai/util/ConcurrentIo.java` (new) | Bounded virtual-thread parallel I/O helper with `Semaphore` concurrency cap, explicit timeout + cancellation on failure/timeout, and SLF4J MDC (`requestId`) propagation. |
| `backend/src/main/java/com/agroai/config/AsyncConfig.java` | Added graceful shutdown (`waitForTasksToCompleteOnShutdown`, 15s await) to `analysisTaskExecutor` and registered `ioConcurrency` bean (`destroyMethod = "close"`). |
| `backend/src/main/java/com/agroai/repository/FieldRepository.java` | Added `default List<Field> findByIds(List<String> fieldIds)` contract. |
| `backend/src/main/java/com/agroai/repository/FirestoreFarmRepository.java` | Implemented chunked `db.getAll(DocumentReference...)` (100/chunk, 15s timeout) in `findByIds` with order preservation & deduplication, plus `farmCache` with write-through invalidation. |
| `backend/src/main/java/com/agroai/repository/FirestoreFieldRepository.java` | Implemented chunked `db.getAll(DocumentReference...)` (100/chunk, 15s timeout) in `findByIds`, plus `fieldCache` with write-through invalidation. |
| `backend/src/main/java/com/agroai/repository/FirestoreFieldMonitoringRepository.java` | Removed singleton `synchronized` monitor lock from live Firestore path of `deleteWithActivity` (kept synchronized strictly for in-memory fallback); added 15s timeouts to `firestorePage` `.get()` calls. |
| `backend/src/main/java/com/agroai/service/AgriculturalAnalysisService.java` | Parallelized the 4 independent reads in `getFieldIntelligence()` (preserving auth-first ordering) and parallelized per-field reads in `getLatestForFarm()` using bounded `ConcurrentIo`. |
| `backend/src/main/java/com/agroai/service/SoilTelemetryService.java` | Parallelized per-field reads in `latestForFarm()` using bounded `ConcurrentIo`. |
| `backend/src/main/java/com/agroai/service/DiseaseAnalysisService.java` | Parallelized per-field reads in `listForFarm()` and `getLatestForFarm()`. Added optional `async=true` execution path with MDC propagation, idempotent race handling, and real persisted `PENDING` → `PROCESSING` → `COMPLETED`/`FAILED` lifecycle. |
| `backend/src/main/java/com/agroai/controller/FieldMonitoringController.java` | Added `@RequestParam(defaultValue = "false") boolean async` to `POST .../disease-analyses`; returns `202 Accepted` when `async=true`, preserving `201 Created` default for backward compatibility. |
| `backend/src/main/java/com/agroai/controller/FarmerWorkspaceController.java` | Replaced sequential per-assignment `fieldRepository.findById` N+1 loop with single batched `fieldRepository.findByIds(...)`. |
| `backend/src/main/java/com/agroai/service/FieldAssignmentService.java` | Replaced sequential per-assignment `fieldRepository.findById` N+1 loop in `getAssignmentsByFarm` / `getAssignmentsByFarmPage` with batched `preloadFields(...)`. |
| `backend/src/main/java/com/agroai/service/JobService.java` | Replaced sequential per-job `farmRepository.findById` N+1 loop in `getPublicJobs` with batched `farmRepository.findByIds(...)`. |
| `backend/src/main/java/com/agroai/service/IrrigationPlanningService.java` | Removed redundant second `authorization.requireReadAccess(...)` call in `create()`, reusing the `Field` already returned by `requireWriteAccess`. |

### Zero-Dependency Bounded TTL Caching & Single-Flight Probe
| File | Change |
|---|---|
| `backend/src/main/java/com/agroai/util/ScopedTtlCache.java` (new) | Zero-dependency, thread-safe, bounded TTL cache with `CacheStats` (hits, misses, evictions, size) and key/prefix invalidation. |
| `backend/src/main/java/com/agroai/config/CacheConfig.java` (new) | Configures `farmCache`, `fieldCache`, `membershipCache` (30s TTL default), and `unreadCountCache` (15s TTL default). |
| `backend/src/main/java/com/agroai/repository/FarmMembershipRepository.java` | Wired `membershipCache` on `findMembership` with immediate invalidation on `saveMembership`, `saveMembershipInTransaction`, `revokeMembership`, and `clearAllForTesting`. |
| `backend/src/main/java/com/agroai/repository/FirestoreNotificationRepository.java` | Wired `unreadCountCache` on `countUnreadByRecipient` with immediate invalidation on `save`, `saveIfAbsent`, `markAsRead`, and `markAllAsRead`. |
| `backend/src/main/java/com/agroai/service/AiInferenceClient.java` | Added `ReentrantLock` single-flight coalescing on `availability()` cache expiry plus hit/miss counters (`getAvailabilityCacheHits`, `getAvailabilityCacheMisses`). |

### Tests Added / Updated
| File | Coverage |
|---|---|
| `backend/src/test/java/com/agroai/security/DefaultFirebaseTokenVerifierUnitTest.java` | Verifies `mock.jwt.token.owner` is rejected by default (`allowMockTokens=false`). |
| `backend/src/test/java/com/agroai/controller/ApplicationControllerIntegrationTest.java` | Verifies `OBSERVER` receives `403 Forbidden` on applicant PII/history/messages, and cross-farm application lookup returns `404 Not Found`. |
| `backend/src/test/java/com/agroai/service/JobServiceTest.java` | Added `findByIds` stub matching batched `JobService.getPublicJobs`. |
| `backend/src/test/java/com/agroai/perf/ConcurrencyAndCacheTest.java` (new) | 8 tests covering `ScopedTtlCache` bounds/TTL/isolation, `ConcurrentIo` concurrency cap/order/MDC, timeout cancellation, write-through cache invalidation across all 4 repos + `findByIds`, concurrent idempotent async disease inference lifecycle, 8-thread concurrent payment creation without duplicates/lost writes, field-level authorization isolation in parallel `getLatestForFarm`, and single-flight coalescing in `AiInferenceClient.availability()`. |
| `backend/src/test/java/com/agroai/perf/PerformanceBenchmarkTest.java` (new) | Controlled latency benchmark (opt-in via `-Dagroai.perf.bench=true`). |

---

## 3. Verification Results

### Backend Full Test Suite
Command:
```powershell
Set-Location "D:\agro-ai-java-project\backend"
.\mvnw.cmd test
```
Result: **PASS (`BUILD SUCCESS`, exit code `0`, `58.781 s`)**
- `Tests run: 438, Failures: 0, Errors: 0, Skipped: 2`
- Skipped:
  1. `R2ImageStorageLiveSmokeTest` (requires live Cloudflare R2 credentials)
  2. `PerformanceBenchmarkTest` (opt-in via `-Dagroai.perf.bench=true`)

### Frontend Preservation & Production Build
- `git diff --stat -- "frontend/"`: **empty** (zero frontend files or protected fetchers modified).
- Baseline frontend production build (`pnpm run build`): **PASS** (exit code `0`, `241 modules transformed`, built in `1.52s`).

---

## 4. Remaining Bottlenecks, Risks & Limitations

1. **Python TFLite inference lock (`ai-service/app/services/disease_detection_service.py`):** Single `threading.Lock` serializes all TFLite inferences inside one Python process. Scaling throughput requires multi-worker processes or an interpreter pool in Python — Java concurrency alone cannot speed up Python inference.
2. **Remaining un-timed Firestore `.get().get()` calls:** Some repository methods outside the hot monitoring/entity paths still call `.get().get()` without explicit timeout parameters. Because Java 21 virtual threads are now enabled, these no longer pin OS platform threads, though adding explicit timeouts uniformly is a good follow-up.
3. **Cache consistency across multiple backend instances:** `ScopedTtlCache` is process-local (30s entity TTL / 15s unread TTL). If horizontally scaled to multiple replicas, stale windows up to TTL can occur unless moved to Redis or tuned down.
4. **Live Firestore & AI service benchmarks NOT TESTED:** Real-world p50/p95/p99 against Cloud Firestore and FastAPI TFLite must be measured once deployed/running with live credentials.
5. **Composite indexes:** `agroai.notifications.indexed-queries.enabled` remains `false` by default until Firestore composite indexes are deployed and `READY`.
6. **Typo in `DiseaseResearchService.buildTelemetryContext()`:** Checks `"HUMIDITY"` and `"PH"` instead of `"RELATIVE_HUMIDITY"` and `"SOIL_PH"` (left untouched to keep this change set focused).
7. **Frontend/Infra optimizations:** Documented separately in `docs/PERFORMANCE_OPTIMIZATION_PLAN.md` (Vercel immutable asset cache headers, Tailwind CDN removal, WebP/AVIF images, polling backoff, HTTP gzip/brotli compression).
