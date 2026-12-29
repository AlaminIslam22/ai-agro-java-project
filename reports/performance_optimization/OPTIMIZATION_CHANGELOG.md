# AgroAI — Optimization Changelog

Every change below is strictly minimal, targeted at a proven bottleneck, and preserves all existing routes, authentication, authorization, API contracts, telemetry logic, and UI design.

## 1. Non-blocking Google Fonts & Material Symbols
- **File:** `frontend/index.html`
- **Why:** Both Google Fonts stylesheets blocked first render waiting on external CSS.
- **Change:** Loaded both stylesheets with `media="print" onload="this.media='all'"` plus `<noscript>` fallback.
- **Preserved:** Identical fonts (`Plus Jakarta Sans`, `Hind Siliguri`, `Material Symbols Outlined`), anti-flash theme/language init script, and Tailwind config.

## 2. Remove Artificial 650 ms Route Transition Delay
- **File:** `frontend/src/components/common/RouteTransitionLoader.tsx`
- **Why:** Every navigation triggered four chained `setTimeout` calls lasting 650 ms (even on cached routes and first mount) and ignored `prefers-reduced-motion`.
- **Change:** Skipped first mount, added `prefers-reduced-motion: reduce` check, and replaced the 4-timer width animation with a single 180 ms GPU-composited `transform` indicator (`agro-indeterminate-bar` with `willChange: 'transform'`).
- **Preserved:** Accessible `role="progressbar"` loading feedback and brand green gradient.

## 3. Deduplicated Route-Chunk Prefetching Helper
- **File:** `frontend/src/utils/routePrefetch.ts` (new)
- **Test:** `frontend/src/utils/routePrefetch.test.ts` (new)
- **Why:** Lazy route chunks previously began downloading only after the user clicked a link.
- **Change:** Added a lightweight `prefetchRoute(path)` helper covering 46 public, owner, and farmer routes, with query/hash stripping, `Set` deduplication, and retry-on-error cleanup.
- **Preserved:** Code splitting remains intact — no route is downloaded unless the user hovers or focuses its link (or visits it).

## 4. Keep Shared Layouts Mounted + Hover/Focus Prefetching
- **Files:**
  - `frontend/src/components/layout/DashboardLayout.tsx`
  - `frontend/src/components/layout/PublicLayout.tsx`
  - `frontend/src/components/landing/LandingNavbar.tsx`
  - `frontend/src/components/landing/LandingHero.tsx`
- **Why:** Global `<Suspense>` around `<Routes>` could unmount the shared sidebar/header/footer when switching to an uncached lazy route.
- **Change:** Wrapped `<Outlet />` inside both `DashboardLayout` and `PublicLayout` with local `<Suspense>` boundaries using lightweight inline spinners, and attached `onMouseEnter` / `onFocus` prefetch calls to navigation and CTA links.
- **Preserved:** All routes, role-based navigation groups, `ProtectedRoute` security checks, mobile drawers, search, notifications, and styling remain unchanged.

## 5. Dynamic `firebase/analytics` Import & Chunk Split
- **Files:**
  - `frontend/src/services/firebase.ts`
  - `frontend/vite.config.ts`
- **Why:** `firebase/analytics` was bundled into the monolithic `519.03 kB` `vendor-firebase` chunk and invoked `isSupported()` eagerly during startup.
- **Change:** Dynamically imported `firebase/analytics` inside `analyticsPromise` (browser + initialized `app` only) and split `@firebase/analytics` / `firebase/analytics` into its own `vendor-firebase-analytics` chunk (`9.54 kB`, gzip `3.62 kB`).
- **Preserved:** All exports (`app`, `auth`, `db`, `analyticsPromise`, `getFirebaseAuth`, `getFirestoreDb`, `getCurrentIdToken`, `firebaseConfig`, `isFirebaseClientConfigured`) remain 100% compatible.

## 6. Focus Cooldown on Unread Notification Polling
- **File:** `frontend/src/hooks/useNotifications.ts`
- **Why:** Focusing the browser tab right after mount or a scheduled poll fired a redundant `GET` unread-count request.
- **Change:** Added a 10-second `lastUnreadFetchAtRef` cooldown on `fetchUnreadCount()`, updated whenever either `fetchUnreadCount()` or `refresh()` completes.
- **Preserved:** Full 60-second visible-tab polling, explicit `refresh()` on bell open, pagination, optimistic mark-as-read/all-read, and error handling remain unchanged.

## Deferred / Not Changed (Intentional Safety)
- `https://cdn.tailwindcss.com` in `index.html`: migrating off CDN runtime compilation requires a dedicated visual-QA pass across every route to avoid styling regressions.
- `firebase/firestore` eager import in `firebase.ts`: retained to guarantee synchronous `db` / `getFirestoreDb()` contract for existing callers and tests.
- No backend files were modified; all backend API contracts remain untouched.
