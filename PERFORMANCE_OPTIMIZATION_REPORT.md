# AgroAI — Performance Optimization Report

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Base Commit:** `5299ac7` (`main...origin/main`)  
**Related Docs:** [PERFORMANCE_OPTIMIZATION_PLAN.md](file:///d:/agro-ai-java-project/docs/PERFORMANCE_OPTIMIZATION_PLAN.md), [PERFORMANCE_BASELINE.md](file:///d:/agro-ai-java-project/reports/PERFORMANCE_BASELINE.md), [PERFORMANCE_AFTER_OPTIMIZATION.md](file:///d:/agro-ai-java-project/reports/PERFORMANCE_AFTER_OPTIMIZATION.md)

## 1. Backend Java 21 Concurrency & Firestore Optimizations

| Optimization | Files | Impact |
|---|---|---|
| Virtual Threads + Bounded Concurrency | `application.yml`, `AsyncConfig.java`, `ConcurrentIo.java` | Enabled `spring.threads.virtual.enabled: true`, semaphore-bounded `ConcurrentIo` with timeout, cancellation, and MDC `requestId` propagation, plus graceful shutdown (15s) on `analysisTaskExecutor`. |
| Parallel Independent Reads | `AgriculturalAnalysisService.java`, `SoilTelemetryService.java`, `DiseaseAnalysisService.java` | Parallelized 4 independent reads in `getFieldIntelligence()` and per-field fan-out in farm-level summary endpoints. |
| Firestore Batch Reads (N+1 Removal) | `FieldRepository.java`, `FirestoreFarmRepository.java`, `FirestoreFieldRepository.java`, `FarmerWorkspaceController.java`, `FieldAssignmentService.java`, `JobService.java` | Chunked `db.getAll(...)` (100/chunk, 15s timeout) with order preservation and deduplication. |
| Scoped TTL Caching | `ScopedTtlCache.java`, `CacheConfig.java`, `FarmMembershipRepository.java`, `FirestoreNotificationRepository.java` | Zero-dependency bounded TTL caches for `Farm`, `Field`, `FarmMembership` (30s TTL), and `unreadCount` (15s TTL) with write-through invalidation. |
| Lock Contention & Timeouts | `FirestoreFieldMonitoringRepository.java`, `IrrigationPlanningService.java` | Removed singleton `synchronized` lock from live Firestore path in `deleteWithActivity`; added 15s timeouts to `firestorePage` `.get()` calls; removed redundant `requireReadAccess` in `create()`. |
| AI Single-Flight Coalescing | `AiInferenceClient.java` | Added `ReentrantLock` single-flight coalescing on `availability()` cache expiry with hit/miss counters. |
| Optional Async Disease Analysis | `FieldMonitoringController.java`, `DiseaseAnalysisService.java` | Added `async=false` default param to `POST .../disease-analyses`; `async=true` returns `202 Accepted` with real persisted `PENDING` lifecycle and idempotent race handling. |
| HTTP Response Compression | `backend/src/main/resources/application.yml` | Enabled `server.compression.enabled: true` (`min-response-size: 1024`) for `application/json`, `text/plain`, `text/css`, `text/javascript`, `application/javascript`, `image/svg+xml`. |

### Controlled Backend Benchmark Results
Measured via opt-in `PerformanceBenchmarkTest` (`-Dagroai.perf.bench=true`) using simulated 20 ms Firestore RTT / 50 ms AI availability RTT, 10 fields/farm, 10 iterations:

| Benchmark | Baseline Avg | Optimized Avg | Speedup / Change | Baseline p50/p95/p99 | Optimized p50/p95/p99 |
|---|---:|---:|---:|---:|---:|
| `getFieldIntelligence` (1 field) | 186.6 ms | **93.4 ms** | **2.00× (-50.0%)** | 187 / 188 / 188 ms | 93 / 95 / 95 ms |
| `getLatestForFarm` (Agri, 10 fields) | 999.0 ms | **124.3 ms** | **8.04× (-87.6%)** | 998 / 1015 / 1015 ms | 124 / 127 / 127 ms |
| `latestForFarm` (Telemetry, 10 fields) | 685.6 ms | **124.0 ms** | **5.53× (-81.9%)** | 686 / 692 / 692 ms | 124 / 125 / 125 ms |
| `getLatestForFarm` (Disease, 10 fields) | 686.6 ms | **124.0 ms** | **5.54× (-81.9%)** | 685 / 700 / 700 ms | 124 / 125 / 125 ms |
| `burst8x_getFieldIntelligence` (8 concurrent) | 178.8 ms (wall 187 ms) | **88.6 ms** (wall **91 ms**) | **2.02× avg / 2.05× wall** | — | — |

> **Honesty Note:** These figures come from a **controlled simulated-latency benchmark**, not live Cloud Firestore or production network traffic. Re-run against staging/production load testing to measure real-world tail latencies.

## 2. Frontend Speed & Asset Optimizations

### WebP Image Conversion (`quality=80`, OpenCV; original JPEGs preserved)

| Asset | Original Source Size | WebP Source Size | Source Savings | Dist Build Comparison |
|---|---:|---:|---:|---|
| `disease-leaf-scan.webp` | 779.3 KB | 92.7 KB | -88.1% | `798.02 kB` → `94.94 kB` |
| `hero-agriculture.webp` | 806.2 KB | 142.1 KB | -82.4% | `825.52 kB` → `145.49 kB` |
| `paddy-harvest.webp` | 839.5 KB | 128.9 KB | -84.6% | `859.64 kB` → `132.01 kB` |
| `aerial-crop-field.webp` | 1,397.0 KB | 393.1 KB | -71.9% | `1,430.57 kB` → `402.51 kB` |
| **Total Static Images (`dist/`)** | — | — | — | **`3,913.75 kB` → `774.95 kB` (-80.2%, saved `3,138.80 kB`)** |

Updated all 8 component/page imports: `AiIntelligenceShowcase.tsx`, `LandingHero.tsx`, `LandingSections.tsx`, `DiseaseDetectionCard.tsx`, `FieldHistoryDashboard.tsx`, `DashboardPage.tsx`, `FarmerFieldDetailsPage.tsx`, `LoginPage.tsx`.

### Additional Frontend Optimizations
- **Hero LCP hints (`LandingHero.tsx`):** Added `width={1376} height={768} fetchPriority="high" decoding="async"`.
- **Background-tab polling guard (`IoTDeviceConnectionPanel.tsx`):** Added `document.visibilityState === 'visible'` check on the 20s polling interval to stop wasted background API calls.
- **Immutable asset caching (`frontend/vercel.json`):** Set `public, max-age=31536000, immutable` on `/assets/(.*)` while keeping `no-cache, no-store, must-revalidate` on `/` and `/index.html`.

### Production JS/CSS Bundle Sizes (`vite build`, 1.66 s, 241 modules)
- `dist/index.html`: `7.91 kB` (`1.70 kB` gzip)
- `dist/assets/index-*.js`: `110.24 kB` (`26.65 kB` gzip)
- `dist/assets/vendor-react-*.js`: `257.84 kB` (`81.93 kB` gzip)
- `dist/assets/vendor-firebase-*.js`: `519.03 kB` (`157.05 kB` gzip)
- `dist/assets/vendor-utils-*.js`: `57.37 kB` (`21.27 kB` gzip)
- `dist/assets/index-*.css`: `5.86 kB` (`1.72 kB` gzip)
- `dist/assets/FieldMonitoringPanel-*.css`: `1.03 kB` (`0.37 kB` gzip)

## 3. Documented Future Scaling Items (Not Modified Here)
- **Tailwind CDN (`PERF-08`):** `frontend/index.html` still loads `https://cdn.tailwindcss.com`. Migrating to build-time Tailwind (`@tailwindcss/vite`) is tracked as a separate styling milestone to avoid regressing custom design tokens.
- **TFLite Inference Lock (`PERF-09`):** `ai-service/app/services/disease_detection_service.py` serializes TFLite inference behind a single `threading.Lock`. Increasing concurrent Python inference throughput requires multi-worker processes or an interpreter pool.
- **Distributed Cache:** `ScopedTtlCache` is process-local. If the backend scales horizontally to multiple replicas, replace or back it with Redis for cross-instance invalidation.
