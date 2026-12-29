# AgroAI Phase 3 — Authentication Smoke Test

- **Date:** 2026-12-29
- **Firebase Target Project:** `agroai-production-v2` (confirmed via `/api/v1/health/firebase`)
- **Rule Honored:** No tokens were fabricated, no auth checks were bypassed, and no credentials were printed.

## Results Matrix

| Check | Status | Evidence |
|---|---|---|
| Missing Bearer token rejected on `/api/v1/users/me` | **VERIFIED** | HTTP `401` |
| Invalid Bearer token rejected on `/api/v1/users/me` | **VERIFIED** | HTTP `401` (`Firebase token verification rejected: code=INVALID_ID_TOKEN`) |
| Unauthenticated `/dashboard` → `/login` redirect | **VERIFIED** | Chromium redirected cleanly (`protectedRedirectOk: true`) |
| Unauthenticated `/farmer/dashboard` → `/login` redirect | **VERIFIED** | Chromium redirected cleanly (`farmerRedirectOk: true`) |
| Client routing & auth unit tests (`roleRouting.test.ts`, `RegistrationRoleFlow.test.tsx`, `firebase.test.ts`) | **VERIFIED** | All passed inside `38/38` Vitest suite (`218/218` tests) |
| Live user Login (email/password via Firebase Auth) | **BLOCKED** | No authorized test-account email/password credentials supplied for interactive sign-in |
| Live user Logout | **BLOCKED** | Depends on active authenticated session |
| Session persistence after browser refresh (live) | **BLOCKED** | Depends on active authenticated session |
| Live Role-Based Access (`OWNER` / `MANAGER` / `FARMER`) | **BLOCKED** | Depends on authenticated accounts |
| Authenticated navigation after login | **BLOCKED** | Depends on authenticated session |

## Exact Blocker

To complete live authenticated browser tests without bypassing security, an authorized test account's sign-in must be performed interactively by the owner (or via a dedicated CI test credential provided out-of-band).
