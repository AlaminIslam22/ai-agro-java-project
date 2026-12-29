# AgroAI Phase 4 — Validation & Regression Report

- **Date:** 2026-12-29

## 1. Configuration & Index Validation

| Check | Status | Evidence |
|---|---|---|
| `firestore.indexes.json` JSON validity | **VERIFIED** | Parsed cleanly (`26` indexes) |
| Duplicate index check | **VERIFIED** | `0` duplicates |
| `public_farms` index matches Java query | **VERIFIED** | `status ASC`, `visibility ASC`, `registeredAt DESC`, `__name__ DESC` |
| `notification_outbox` index matches Java query | **VERIFIED** | `status ASC`, `nextAttemptAtEpochMs ASC`, `__name__ ASC` |
| `.firebaserc` targets `agroai-production-v2` | **VERIFIED** | `default` and `production` → `agroai-production-v2` |
| Firebase CLI authenticated account | **VERIFIED** | `suyabamin01@gmail.com` (lacks IAM access to `agroai-production-v2`) |
| Index deployment state in cloud | **NOT ACTIVE** | Not deployed (owner action required) |

## 2. Application Regression Status

- **Frontend tests & build:** Unchanged since Phase 3 (`38/38` files, `218/218` tests passed; `vite build` `891 ms`) — no source files were modified in Phase 4.
- **Backend health:** Running from Phase 3 (`200 UP` on `/actuator/health`, `/api/v1/health`, `/api/v1/health/firebase`, `/api/v1/health/data-mode`).
- **`GET /api/v1/public/farms`:** **FAILED (expected until deployed)** — still returns HTTP `503` (`FAILED_PRECONDITION`) because the composite index is not yet deployed and `ACTIVE` in `agroai-production-v2`.

## 3. Manual Owner Action Required (Deploy Indexes)

Using an account with Owner / Firebase Admin IAM role on `agroai-production-v2`:
```powershell
firebase login --reauth
firebase deploy --project agroai-production-v2 --only firestore:indexes,firestore:rules
```
Wait until all 26 indexes show **Enabled / ACTIVE** in the Firebase Console (`Firestore Database → Indexes`), then verify:
```powershell
Invoke-WebRequest -Uri "http://127.0.0.1:8080/api/v1/public/farms" -UseBasicParsing
```
Expected after activation: **HTTP `200`** (with `success: true`).

## 4. Manual Authenticated Browser Smoke-Test Checklist

1. Open `http://127.0.0.1:5173/login` in your browser and sign in with your own authorized account (do **not** share passwords or tokens).
2. Confirm redirect to `/dashboard` (owner) or `/farmer/dashboard` (farmer) without flickering or blank screens.
3. Refresh the page (`F5`) and verify session persists cleanly.
4. Click **My Farms** → **Fields** → open a **Regular Field** and an **Automatic IoT Field** → verify sidebar/header stays mounted during navigation.
5. Check DevTools Console and Network tab for `0` unexpected 4xx/5xx or duplicate unread-count requests.
6. Click **Logout** and confirm redirect to `/login` and that revisiting `/dashboard` redirects back to `/login`.
