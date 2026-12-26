# AgroAI — Backend Performance Baseline Report

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Baseline Commit:** `5299ac7` (`main...origin/main`, clean working tree)  
**JVM:** Eclipse Temurin OpenJDK `21.0.13+9` LTS  
**Framework:** Spring Boot `3.3.6` (Tomcat platform threads; virtual threads disabled)  

---

## 1. Environment & Methodology

Because live Cloud Firestore credentials and the live FastAPI AI service are not running in this offline environment, baseline measurements are strictly categorized:

- **MEASURED (Offline Automated Test Suite):** Exact Surefire counts across all 70 offline backend test suites.
- **MEASURED (Controlled I/O-Latency Benchmark):** `com.agroai.perf.PerformanceBenchmarkTest` run with `-Dagroai.perf.bench=true` using realistic simulated RTTs:
  - Simulated Firestore document/page read latency: **20 ms**
  - Simulated FastAPI AI availability probe latency: **50 ms**
  - Active fields per farm: **10 fields**
  - Iterations per scenario: **10** (after 1 warmup pass per method)
  - Concurrent burst: **8 simultaneous requests** on virtual threads
- **MEASURED (Frontend Production Build):** Exact Vite `8.4.0` build timings and bundle sizes.
- **NOT TESTED (Live Cloud Production):** Live Cloud Firestore, live R2, and live FastAPI TFLite p50/p95/p99 latencies were not measured against deployed infrastructure.

---

## 2. Controlled Backend Latency & Read-Count Baseline

Command:
```powershell
Set-Location "D:\agro-ai-java-project\backend"
.\mvnw.cmd test "-Dtest=PerformanceBenchmarkTest" "-Dagroai.perf.bench=true"
```
Result: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (Time elapsed: `31.20 s`, `BUILD SUCCESS`)

| Scenario | Avg (ms) | p50 (ms) | p95 (ms) | p99 (ms) | DB Reads / Req | AI Calls / Req |
|---|---:|---:|---:|---:|---:|---:|
| `getFieldIntelligence` (1 field) | **186.6** | **187.0** | **188.0** | **188.0** | 4.0 | 1.0 |
| `getLatestForFarm` — Agricultural (10 fields) | **999.0** | **998.0** | **1015.0** | **1015.0** | 32.0 | 0.0 |
| `latestForFarm` — Soil Telemetry (10 fields) | **685.6** | **686.0** | **692.0** | **692.0** | 22.0 | 0.0 |
| `getLatestForFarm` — Disease (10 fields) | **686.6** | **685.0** | **700.0** | **700.0** | 22.0 | 0.0 |
| `burst8x_getFieldIntelligence` (8 concurrent) | **178.8** | **179.0** | **179.0** | **179.0** | 4.0 | 1.0 |

- Concurrent 8x burst wall-clock time: **187 ms**
- JVM used heap at end of benchmark: **40 MB**
- JVM live threads at end of benchmark: **18**
- Baseline cache hit/miss ratio (for Farm/Field/Membership/UnreadCount entities): **N/A (no entity cache implemented)**
- Baseline Firestore `db.getAll(...)` batch read usage: **0 call sites**
- Baseline blocking `.get().get()` occurrences across `backend/src/main/java`: **67 lines** (only 1 with explicit timeout)

### Why the Baseline Numbers Are High
- `getFieldIntelligence`: executes `requireReadAccess` (20ms) + `ai_analysis_results` page (20ms) + `soil_telemetry` page (20ms) + `aiClient.availability()` (50ms) + `irrigation_plans` page (20ms) sequentially (plus overhead).
- `getLatestForFarm` (Agri, 10 fields): 1 `requireFarmReadAccess` + 1 `findByFarmId` + 10 × (`requireReadAccess` + canonical page + local page) = **32 sequential RTTs** (~999 ms).
- `latestForFarm` (Telemetry, 10 fields) & `getLatestForFarm` (Disease, 10 fields): 1 `requireFarmReadAccess` + 1 `findByFarmId` + 10 × (`requireReadAccess` + page) = **22 sequential RTTs** (~686 ms).

---

## 3. Baseline Test Suite & Frontend Build

### Backend Offline Test Suite
Command:
```powershell
Set-Location "D:\agro-ai-java-project\backend"
.\mvnw.cmd test -q
```
Aggregated Surefire XML results across all 70 suites:
- **Suites:** `70`
- **Tests:** `426`
- **Failures:** `0`
- **Errors:** `0`
- **Skipped:** `1` (`R2ImageStorageLiveSmokeTest` — requires live R2 credentials)

> Note: PowerShell reported exit code `1` due to `2>&1` redirecting native stderr lines in PS 5.1; Surefire XML confirmed `Failures=0, Errors=0`.

### Frontend Production Build Baseline
Command:
```powershell
Set-Location "D:\agro-ai-java-project\frontend"
pnpm run build
```
- Exit code: `0`
- Build time: `1.52s` (`241 modules transformed`)
- Notable large assets/chunks:
  - `dist/assets/aerial-crop-field-CM-pWzb-.jpg` — `1,430.57 kB`
  - `dist/assets/paddy-harvest-BiFDSX8o.jpg` — `859.64 kB`
  - `dist/assets/hero-agriculture-wtdRuVPM.jpg` — `825.52 kB`
  - `dist/assets/disease-leaf-scan-xwrnNWog.jpg` — `798.02 kB`
  - `dist/assets/vendor-firebase-DKTduR5t.js` — `519.03 kB` (`157.05 kB` gzip)
  - `dist/assets/vendor-react-C3jhrzAF.js` — `257.84 kB` (`81.93 kB` gzip)
  - `dist/assets/index-B0HgBi1b.js` — `110.24 kB` (`26.66 kB` gzip)

---

## 4. Python AI Service Concurrency Baseline (Source-Verified)
- `ai-service/app/services/disease_detection_service.py` protects the single TFLite `Interpreter` with `self._lock = threading.Lock()`.
- All concurrent image inference calls are serialized on that lock because TFLite `Interpreter` is not thread-safe.
- **Implication:** Java-side multithreading improves backend request responsiveness and frees Tomcat/virtual threads, but **cannot increase single-process Python TFLite inference throughput**.
- Live AI inference latency: **NOT TESTED** (AI service not started in this run).
