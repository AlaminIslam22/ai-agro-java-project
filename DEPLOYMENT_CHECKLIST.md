# AgroAI — Production Deployment Checklist

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Base Commit:** `5299ac7` (local changes uncommitted — commit and push only after explicit approval)

## 1. Pre-Deploy Security Checklist
- [x] `agroai.security.allow-mock-tokens` defaults to `false` in `backend/src/main/resources/application.yml`.
- [ ] Confirm production environment does **not** set `AGROAI_ALLOW_MOCK_TOKENS=true` (or equivalent override).
- [x] Backend restricts applicant PII/history/messages to applicant or active `OWNER`/`MANAGER` (`JobApplicationService.java`, `RecruitmentController.java`).
- [x] `firestore.rules` restricts `applications`, `application_history`, and `application_messages` reads using `isFarmManager(farmId)`.
- [ ] **Deploy updated `firestore.rules`** via Firebase CLI (`firebase deploy --only firestore:rules`) and verify `OBSERVER` read denial against the emulator or staging project.
- [ ] Rotate any previously exposed API/service keys (including `AGROAI_AI_SERVICE_KEY` if still active) — **never** print or commit secret values.

## 2. Frontend (Vercel) Checklist
- [x] Empty `build.env.VITE_API_BASE_URL` override removed from `frontend/vercel.json`.
- [x] `apiClient.ts` no longer falls back to `http://localhost:8080/api/v1` in production builds (`import.meta.env.DEV` guard added).
- [ ] Set `VITE_API_BASE_URL` in Vercel **Project Settings → Environment Variables** (Production & Preview) to the actual HTTPS Spring Boot backend URL (e.g., `https://<backend-host>/api/v1`).
- [ ] Verify deployed HTTP headers:
  - `/assets/*` returns `Cache-Control: public, max-age=31536000, immutable`.
  - `/` and `/index.html` return `Cache-Control: no-cache, no-store, must-revalidate`.
- [ ] Verify SPA nested-route refreshes work without `404`.
- [ ] Verify `.webp` images load properly across Landing, Login, Dashboard, and Field Details pages.

## 3. Backend (Spring Boot / Java 21) Checklist
- [ ] Deploy on a **Java 21** runtime (required for Virtual Threads).
- [x] `spring.threads.virtual.enabled: true` configured.
- [x] HTTP response compression enabled (`server.compression.enabled: true`, `min-response-size: 1024`).
- [ ] Configure production environment variables (Firebase Admin credentials, CORS allowed origins matching the Vercel frontend origin, `AGROAI_AI_SERVICE_URL`, `AGROAI_AI_SERVICE_KEY`, R2 credentials).
- [ ] Verify `/actuator/health` returns `200 UP` and responses include `Content-Encoding: gzip` when `Accept-Encoding: gzip` is sent.
- [ ] Note: `ScopedTtlCache` is process-local. If running >1 replica, plan a Redis migration or accept up to 30s/15s per-instance cache TTL lag.

## 4. AI Service (FastAPI / Python 3.12) Checklist
- [x] Blank/solid-color image rejection (`422 BLANK_IMAGE`) active.
- [x] Optional env var `AGROAI_DISEASE_MIN_CONFIDENCE` (default `0.45`) adds low-confidence disclaimer when scores are below threshold.
- [ ] Set `AGROAI_AI_SERVICE_KEY` matching the backend's configured key.
- [ ] Keep service private/internal or authenticated behind the service key; never expose the key to the frontend.
- [ ] Verify TFLite model loads cleanly at startup and health check returns `200`.

## 5. Post-Deploy Verification (Required Before Sign-Off)
- [ ] Smoke test Owner, Manager, Observer, and Farmer logins (verify mock tokens rejected in production).
- [ ] Verify `OBSERVER` receives `403` on applicant PII via both Spring Boot API and direct Firestore read.
- [ ] Verify cross-farm application lookup returns `404`.
- [ ] Run real disease detection upload (confirm blank image returns `422 BLANK_IMAGE` and real leaf returns `200`).
- [ ] Verify physical ESP32 + FC-28 telemetry reaches its assigned field only (Normal Field unaffected).
- [ ] Measure real staging/production p50/p95/p99 latencies against live Firestore.
