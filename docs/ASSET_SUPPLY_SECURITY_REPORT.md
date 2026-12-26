# AgroAI — Asset Supply, Field Costs & Audit Security Report

## Defense-in-Depth Architecture
1. **Firestore Security Rules (`firestore.rules`):**
   - `asset_catalog`: Authenticated read-only (`allow write: if false`).
   - `asset_orders`, `asset_order_history`, `asset_confirmations`, `field_costs`, `field_cost_history`, `annual_farm_audits`: **All direct client reads and writes denied** (`allow read, write: if false`), matching AgroAI's monitoring security model so every read/write passes through the authenticated Spring Boot backend API.
2. **Backend Authorization (`FirebaseUserDetails`):**
   - Every endpoint validates active farm membership (`FarmMembershipRepository`), farm ownership (`OWNER`), or active field assignment (`FieldAssignmentRepository`), plus explicit `field.getFarmId().equals(farmId)` checks to prevent IDOR and cross-farm/cross-field access.
   - `OBSERVER` users cannot submit asset orders, update order statuses, confirm receipts, create/edit/delete costs, or generate/finalize/amend annual audits (`403 AccessDeniedException`).
   - `MANAGER` users do not automatically receive financial editing or audit finalization privileges.
   - Production profile (`prod`/`production`) fails closed if Cloud Firestore is not initialized (in-memory fallback disabled).
3. **Integrity & Audit Trail:**
   - Idempotency key on asset order creation prevents duplicate orders and duplicate owner notifications.
   - State-transition allowlist prevents illegal jumps (e.g., `PENDING` → `SENT` is rejected).
   - `SENT` never auto-marks `RECEIVED`; farmer confirmation events are stored separately and permanently.
   - `FieldCost` uses exact `BigDecimal` arithmetic stored as decimal strings in Firestore (`BDT`). Deletions are soft deletes with immutable `CREATED` / `UPDATED` / `SOFT_DELETED` history.
   - `AnnualFarmAudit` snapshots are immutable once `FINALIZED`; amendments always produce a new version (`v2`, `v3`, ...) referencing `previousAuditId`.
