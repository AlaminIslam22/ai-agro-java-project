# AgroAI — Asset Supply, Field Costs & Annual Farm Audit Implementation Plan

**Date:** 2026-12-24  
**Repository:** `D:\agro-ai-java-project`  
**Base Commit:** `5299ac7` (`main...origin/main`, existing local changes preserved)  

---

## 1. Existing Architecture Audit Findings
- **Backend:** Spring Boot 3.3.6 / Java 21 with dual-mode Firestore repositories (`firebaseConfig.isInitialized()` → Cloud Firestore with 15s timeouts; offline/test → thread-safe `ConcurrentHashMap` maps, fail-closed in `prod`).
- **Auth & Authorization:** `FirebaseUser` principal (`uid`) + `FarmMembershipRepository` (`OWNER`, `MANAGER`, `OBSERVER`) + `FieldAssignmentRepository` (active farmer tenure on a field).
- **Notifications:** `NotificationService.tryNotify(...)` persists recipient-scoped `Notification` docs in Firestore `notifications` collection (`resourceType`, `resourceId`, `farmId`).
- **Frontend:** React 19 + TypeScript + Vite + React Router v7 + Material Symbols Outlined icons + `apiClient` (Axios) + `DashboardLayout` + `FieldMonitoringActionsBar` + `useScopedFieldSelection`.
- **Protected Fetchers Preserved:** Zero edits to `apiClient.ts`, `monitoringService.ts`, `farmService.ts`, `fieldService.ts`, `firebase.ts`, `notificationService.ts`, etc. New services live in:
  - `frontend/src/services/assetService.ts`
  - `frontend/src/services/fieldCostService.ts`
  - `frontend/src/services/annualAuditService.ts`

---

## 2. UI Reference Image Audit (`docs/ui-reference/`)
- **Found (1 image):** `AgroAI Field Dashboard Interface-2.png`
  - **Visual language:** Deep navy sidebar (`#07254d`) with AgroAI leaf logo + blue active pill, clean top bar with field selector + notification bell badge + avatar, photographic green field banner with dark translucent farm/field & weather chips, **3×2 pastel rounded feature cards** (Asset Supply / blue, Field Costs / green, Analytics / purple, Annual Audit Report / mint, IoT Monitoring / amber, AI Disease Detection / cyan) each with a circular colored arrow button, and a bottom **Recent Activity** white rounded strip.
- **Missing dedicated reference images:** Separate screenshots for Asset Catalog, Asset Request Summary, Asset Orders, Owner Asset Requests, Field Costs, Cost Summary, and Annual Farm Audit Report are not present in `docs/ui-reference/`. All of those pages derive their visual style directly from `AgroAI Field Dashboard Interface-2.png` (pastel headers/cards, soft rounded borders, navy/primary accents, Material Symbols icons, mobile-first grids).

---

## 3. Data Model & Firestore Collections

All writes go strictly through the authenticated Spring Boot Admin SDK (`allow write: if false` in `firestore.rules`).

| Collection | Doc ID | Scope Fields | Purpose |
|---|---|---|---|
| `asset_catalog` (data-driven seeded defaults + optional overrides) | `assetId` | `categoryId`, `active` | 9 categories, 95+ agricultural assets with stable IDs, units, descriptions, icons |
| `asset_orders` | `ORD-<uuid8>` (server-generated) | `farmId`, `fieldId`, `farmerId`, `idempotencyKey` | Independent order docs with item-level requested/approved/supplied/received/notReceived/returned quantities |
| `asset_order_history` | `aoh-<uuid>` | `orderId`, `farmId`, `fieldId` | Immutable status, supply, and confirmation audit events |
| `asset_confirmations` | `asc-<uuid>` | `orderId`, `farmId`, `fieldId`, `assetItemId` | Item-level farmer receipt confirmations (`RECEIVED`, `NOT_RECEIVED`, `RETURNED`) |
| `field_costs` | `cost-<uuid>` | `farmId`, `fieldId`, `deleted` | Operational cost entries (`BigDecimal` amount, default `BDT`, soft delete) |
| `field_cost_history` | `fch-<uuid>` | `costId`, `farmId`, `fieldId` | Immutable create/update/soft-delete audit events |
| `annual_farm_audits` | `audit-<farmId>-<year>-v<n>` | `farmId`, `reportingYear`, `version`, `status` | Permanent versioned audit snapshots (`DRAFT`, `FINALIZED`, `REOPENED`, `AMENDED`) with source record IDs |

*(Note: Flat top-level collections follow the existing AgroAI Firestore convention — `farms`, `fields`, `field_assignments`, `notifications`, `payments`, `soil_telemetry` — and every record enforces explicit `farmId` + `fieldId` scoping.)*

---

## 4. Backend API Design (`/api/v1`)

### Asset Catalog (`AssetSupplyController`)
- `GET /api/v1/assets/categories` — 9 categories
- `GET /api/v1/assets/catalog?categoryId=&q=&activeOnly=true` — searchable/filterable catalog

### Asset Orders (`AssetSupplyController`)
- `POST /api/v1/farms/{farmId}/fields/{fieldId}/asset-orders` — create new order (supports `idempotencyKey`)
- `GET /api/v1/farms/{farmId}/fields/{fieldId}/asset-orders?status=&size=` — field-isolated orders
- `GET /api/v1/farms/{farmId}/asset-orders?status=&size=` — owner farm-wide requests
- `GET /api/v1/farms/{farmId}/asset-orders/{orderId}` — order details + history + confirmations
- `PATCH /api/v1/farms/{farmId}/asset-orders/{orderId}/status` — Owner transitions (`APPROVED`, `PROCESSING`, `PARTIALLY_SENT`, `SENT`, `CANCELLED`, `REJECTED`) + item-level supplied qty
- `POST /api/v1/farms/{farmId}/fields/{fieldId}/asset-orders/{orderId}/confirmations` — Farmer confirms `RECEIVED` / `NOT_RECEIVED` / `RETURNED` (note required for non-received/returned)

### Field Costs (`FieldCostController`)
- `POST /api/v1/farms/{farmId}/fields/{fieldId}/costs` — add cost (`FARMER` or `OWNER`; `OBSERVER`/`MANAGER` denied)
- `GET /api/v1/farms/{farmId}/fields/{fieldId}/costs?category=&year=&month=&q=&includeDeleted=false` — field-isolated cost list
- `GET /api/v1/farms/{farmId}/fields/{fieldId}/costs/{costId}` — cost details + history
- `PUT /api/v1/farms/{farmId}/fields/{fieldId}/costs/{costId}` — update cost
- `DELETE /api/v1/farms/{farmId}/fields/{fieldId}/costs/{costId}` — soft-delete with reason + audit trail
- `GET /api/v1/farms/{farmId}/fields/{fieldId}/costs/summary?year=` — category, monthly, yearly totals (`BigDecimal`)
- `GET /api/v1/farms/{farmId}/costs/comparison?year=` — authorized farm-wide field cost comparison

### Annual Farm Audit (`AnnualFarmAuditController`)
- `GET /api/v1/farms/{farmId}/annual-audits` — list saved reports & versions
- `POST /api/v1/farms/{farmId}/annual-audits/draft?year=` — generate/refresh `DRAFT` snapshot (Owner only)
- `GET /api/v1/farms/{farmId}/annual-audits/{auditId}` — get report snapshot
- `POST /api/v1/farms/{farmId}/annual-audits/{auditId}/finalize` — lock snapshot as `FINALIZED` (Owner only)
- `POST /api/v1/farms/{farmId}/annual-audits/{auditId}/reopen` — mark `REOPENED` with reason (Owner only)
- `POST /api/v1/farms/{farmId}/annual-audits/{auditId}/amend` — create new versioned `AMENDED` snapshot preserving previous version (Owner only)

---

## 5. Authorization Matrix
| Action | `OWNER` | `FARMER` (assigned) | `MANAGER` | `OBSERVER` | Non-member |
|---|---|---|---|---|---|
| Browse Asset Catalog | ✅ | ✅ | ✅ | ✅ | ❌ (auth req) |
| Create Asset Request (field) | ✅ | ✅ | ❌ | ❌ | ❌ |
| View Field Asset Orders | ✅ | ✅ (assigned) | ✅ | ✅ (read) | ❌ |
| Manage / Approve / Send Order | ✅ | ❌ | ❌ | ❌ | ❌ |
| Confirm Receipt (`RECEIVED`/`NOT_RECEIVED`/`RETURNED`) | ❌ (owner sends) | ✅ (assigned) | ❌ | ❌ | ❌ |
| Add / Edit / Soft-delete Field Cost | ✅ | ✅ (assigned) | ❌ | ❌ | ❌ |
| View Field Costs & Summary | ✅ | ✅ (assigned) | ✅ (read) | ✅ (read) | ❌ |
| View Annual Audit Report | ✅ | ✅ (read) | ✅ (read) | ✅ (read) | ❌ |
| Generate / Finalize / Reopen / Amend Audit | ✅ | ❌ | ❌ | ❌ | ❌ |

---

## 6. Notifications Integration
Reuses existing `NotificationService.tryNotify(...)` with deterministic resource links:
- Farmer submits order → notify Owner(s) (`ASSET_ORDER_SUBMITTED`, `resourceType="ASSET_ORDER"`, `resourceId=orderId`)
- Owner approves / starts processing / partially sends / sends / cancels / rejects → notify Farmer (`ASSET_ORDER_STATUS_UPDATED`)
- Idempotency key on order creation prevents duplicate order submission and duplicate submit notifications.

---

## 7. Frontend Routes & Pages
- **Owner (`/dashboard/...`):**
  - `/dashboard/fields/:fieldId/asset-supply` → `AssetSupplyCatalogPage` (catalog, search, filter, multi-select, request summary submission)
  - `/dashboard/fields/:fieldId/asset-orders` → `AssetOrdersPage` (field orders + tracking + history)
  - `/dashboard/asset-requests` → `OwnerAssetRequestsPage` (farm-wide requests management, approve/reject/process/partial supply/send)
  - `/dashboard/fields/:fieldId/costs` → `FieldCostsPage` (cost entries, add/edit/soft-delete, category/monthly/yearly summary)
  - `/dashboard/farms/:farmId/annual-audit` → `AnnualFarmAuditPage` (year selector, field-wise asset & cost report, finalize/reopen/amend/versions)
  - `/dashboard/annual-audit` → `AnnualFarmAuditPage` (uses active farm)
- **Farmer (`/farmer/...`):**
  - `/farmer/fields/:fieldId/asset-supply` → `AssetSupplyCatalogPage`
  - `/farmer/fields/:fieldId/asset-orders` → `AssetOrdersPage` (includes item-level receipt confirmation)
  - `/farmer/fields/:fieldId/costs` → `FieldCostsPage`
  - `/farmer/annual-audit` → `AnnualFarmAuditPage` (read-only)
- **Dashboard Hub Updates:**
  - `FieldDashboardOverviewPage`: pastel 3×2 feature card grid matching `AgroAI Field Dashboard Interface-2.png` (Asset Supply, Field Costs, Analytics, Annual Audit Report, IoT Monitoring, AI Disease Detection).
  - `FarmOverviewPage` + `DashboardLayout`: navigation links for **Asset Requests** and **Annual Audit Report**.

---

## 8. Implementation Phases & Testing Strategy
1. Phase 1: Plan & audit (this doc).
2. Phase 2: Backend models, DTOs, data-driven 9-category Asset Catalog (`AssetCatalogData` + `AssetSupplyService` + `AssetSupplyController`).
3. Phase 3: Asset orders repository, atomic transitions, partial supply, receipt confirmation, and notifications.
4. Phase 4: Field costs models, `BigDecimal` summaries, soft-delete history repository, service, controller.
5. Phase 5: Annual farm audit models, repository, period aggregation, immutable snapshots, versioning/amendments, controller.
6. Phase 6: Backend JUnit tests (`AssetSupplyServiceTest`, `FieldCostServiceTest`, `AnnualFarmAuditServiceTest`).
7. Phase 7: `firestore.rules` updates + Emulator tests (`[RULE-32]`+).
8. Phase 8: Frontend services, types, pages, routes, and reference-styled `FieldDashboardOverviewPage` / `DashboardLayout` integration.
9. Phase 9: Frontend Vitest tests, `pnpm run build`, Maven tests, Emulator rules tests, and required markdown reports.
