# AgroAI — Global Tractor Loading System

**Date:** 2026-12-25  
**Asset:** `frontend/public/lotties/tractor-loader.lottie` (local, `28,976` bytes — zero runtime external CDN fetches)  
**Player:** `@lottiefiles/dotlottie-react` (lazy-loaded client-side only)

---

## 1. Root Causes of Blank-Page & Loading Issues Found
1. **No React ErrorBoundary around `<Suspense>` routes (`App.tsx`):** Any unhandled runtime exception in a lazy-loaded route or component unmounted the entire React tree, leaving an empty white screen.
2. **Missing `saving` / duplicate-submit state on `FieldCostsPage.tsx`:** Clicking "Save Cost" multiple times could fire duplicate requests without a button-level loading indicator.
3. **Plain text / pulse-only placeholders:** `ProtectedRoute.tsx` showed plain unstyled text (`Loading AgroAI workspace...`), `PageSkeletonLoader.tsx` and `LoadingSkeleton.tsx` used generic gray pulse boxes, and the new Asset Supply / Costs / Audit pages used plain text loading lines.

---

## 2. Reusable Components & Hooks Created

| Artifact | Purpose |
|---|---|
| [AgricultureLoader.tsx](file:///d:/agro-ai-java-project/frontend/src/components/common/AgricultureLoader.tsx) | Reusable tractor loader supporting `compact`, `inline`, `section`, and `fullPage` modes (`xs`/`sm`/`md`/`lg`), lazy `@lottiefiles/dotlottie-react` loading from `/lotties/tractor-loader.lottie`, `LottieErrorBoundary`, `loadError` graceful fallback, `prefers-reduced-motion: reduce` support, and `role="status"`/`aria-live="polite"` accessibility. |
| [AgricultureLoadingOverlay.tsx](file:///d:/agro-ai-java-project/frontend/src/components/common/AgricultureLoadingOverlay.tsx) | Translucent overlay wrapper that keeps underlying dashboard sections visible during active transactions. |
| [AppErrorBoundary.tsx](file:///d:/agro-ai-java-project/frontend/src/components/common/AppErrorBoundary.tsx) | Global route error boundary wrapping `<Suspense>` in `App.tsx` with `Try Again` and `Reload Page` recovery instead of blank white screens. |
| [useAsyncOperation.ts](file:///d:/agro-ai-java-project/frontend/src/hooks/useAsyncOperation.ts) | Reusable async hook with `inFlightRef` duplicate-submission guard, `mountedRef` unmount safety, `getApiErrorMessage` error extraction, and guaranteed `finally` cleanup. |

---

## 3. Global Integration Summary
- **App-wide Suspense & Error Recovery:** `App.tsx` wraps all lazy routes in `<AppErrorBoundary><Suspense fallback={<PageSkeletonLoader />}>` where `PageSkeletonLoader.tsx` renders `<AgricultureLoader mode="fullPage" />`.
- **Authentication Gate:** `ProtectedRoute.tsx` renders `<AgricultureLoader mode="fullPage" message="Loading your farm workspace..." />`.
- **Shared Dashboard & Table Skeletons (`LoadingSkeleton.tsx`):** `type="dashboard"` and `type="row"|"table"` render `<AgricultureLoader />`, upgrading **35+ existing AgroAI pages** (Farms, Fields, AI Analysis, IoT Monitoring, Irrigation, Payments, Jobs, Assignments, Reviews, Activity, Profile) without duplicating loading logic.
- **Asset Supply, Field Costs & Annual Audit Pages:**
  - `AssetSupplyCatalogPage.tsx`: section-level tractor loader for catalog + compact tractor loader inside `"Submit Asset Request"` button.
  - `AssetOrdersPage.tsx`: section-level tractor loader for orders + compact `"Recording confirmation..."` indicator.
  - `OwnerAssetRequestsPage.tsx`: section-level tractor loader for farm requests + compact `"Updating order..."` indicator.
  - `FieldCostsPage.tsx`: section-level tractor loader for cost history + `saving` state with compact `"Saving cost..."` button loader and `finally` cleanup.
  - `AnnualFarmAuditPage.tsx`: section-level tractor loader for audit snapshots + compact `"Generating report..."` button loader.

---

## 4. Usage Guide
```tsx
// Button-level compact loader
<button disabled={saving}>
  {saving ? <AgricultureLoader mode="compact" message="Saving cost..." /> : 'Save Cost'}
</button>

// Section-level loader (preserves sibling dashboard sections)
{loading && <AgricultureLoader mode="section" message="Loading field costs..." />}

// Full-page loader (only for auth / lazy route suspense)
<AgricultureLoader mode="fullPage" message="Loading AgroAI workspace..." />
```
