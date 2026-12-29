# AgroAI Phase 3 — Authenticated Performance Report

- **Date:** 2026-12-29
- **Browser:** Playwright Chromium (`chromium-1254`, headless, `1440×900`)
- **Backend:** Spring Boot running on `http://127.0.0.1:8080` (`agroai-production-v2`, `PRODUCTION` mode)
- **Frontend:** `vite preview` on `http://127.0.0.1:4174`

## 1. Comparable Public / Pre-Auth Measurements (Phase 2 vs Phase 3)

| Metric | Phase 2 (Backend Down) | Phase 3 (Backend Up) | Notes |
|---|---:|---:|---|
| Cold `/` FCP | `1136 ms` | `1040 ms` | Comparable (`−8.5%`) |
| Tailwind CDN `durationMs` | `221 ms` (`blocking`) | `177 ms` (`blocking`) | Still render-blocking |
| Google Fonts `blocking` | `non-blocking` (2/2) | `non-blocking` (2/2) | Confirmed consistently |
| Warm `/` reload | `806 ms` | `808 ms` | Identical |
| `/` → `/login` | `171 ms` | `362 ms` | Single-run variance |
| `/explore` → `/jobs` (incl. 250 ms check) | `472 ms` | `402 ms` | `headerPersisted: true` |
| `/jobs` → `/about` (incl. 250 ms check) | `344 ms` | `325 ms` | `headerPersisted: true` |
| `/about` → `/login` (incl. 250 ms check) | `378 ms` | `361 ms` | `headerPersisted: true` |
| `stuckLoader` after `400 ms` | `false` | `false` | Clean |
| `beforeNavDocs` / `afterNavDocs` | `1` / `1` | `1` / `1` | Zero full reloads |
| Back / Forward | `true` / `true` | `true` / `true` | Working |

## 2. Authenticated Navigation Measurements

| Transition | Status | Reason |
|---|---|---|
| Login → `/dashboard` | **BLOCKED** | No authorized test credentials supplied |
| `/dashboard` → `/dashboard/fields` | **BLOCKED** | Requires authenticated session |
| Field → `/dashboard/monitoring` | **BLOCKED** | Requires authenticated session |
| Dashboard → other internal pages | **BLOCKED** | Requires authenticated session |
| Back / Forward while authenticated | **BLOCKED** | Requires authenticated session |
| Refresh while authenticated | **BLOCKED** | Requires authenticated session |

## 3. Remaining Bottlenecks

1. **Render-blocking Tailwind CDN (`cdn.tailwindcss.com`)** — Confirmed `"blocking"` in every run (`177–221 ms`).
2. **Missing Firestore composite indexes** — Causes `503` on `/api/v1/public/farms` and repeated scheduler warnings on `notification_outbox`.
3. **Eager `firebase/firestore` import** inside `vendor-firebase` (`509.64 kB`).
