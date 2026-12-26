# AgroAI — Post-Implementation Security Audit

**Date:** 2026-12-24  
**Scope:** Asset Supply, Field Costs, Annual Farm Audit, and `firestore.rules`

## Verified Controls
1. **Authentication & Trusted Identity:** All new controllers derive the caller strictly from `@AuthenticationPrincipal FirebaseUserDetails`. No endpoint trusts client-supplied `ownerUid`, `farmerId`, or role fields.
2. **Farm & Field Isolation (IDOR Protection):**
   - `requireFieldBelongsToFarm(farmId, fieldId)` prevents mixing fields across farms.
   - `AssetOrder`, `FieldCost`, and `AnnualFarmAudit` lookups verify `farmId` (and `fieldId` where scoped) before returning or mutating records.
3. **Role Enforcement:**
   - `OBSERVER` is denied (`AccessDeniedException`) on order creation, order status updates, receipt confirmations, cost create/edit/delete, and audit generate/finalize/reopen/amend.
   - `MANAGER` does not automatically receive financial editing or audit finalization rights.
   - `OWNER` is restricted to farms where they hold an `ACTIVE` `OWNER` membership.
   - `FARMER` is restricted to fields where they hold an `ACTIVE` assignment.
4. **Firestore Security Rules (`firestore.rules`):**
   - `asset_catalog`: authenticated read-only (`allow write: if false`).
   - `asset_orders`, `asset_order_history`, `asset_confirmations`, `field_costs`, `field_cost_history`, `annual_farm_audits`: **all direct client reads and writes denied** (`allow read, write: if false`), verified by Firestore Emulator `[RULE-32]` (**32/32 passed**).
5. **Production Fail-Closed Behavior:** `AssetOrderRepository`, `FieldCostRepository`, and `AnnualFarmAuditRepository` throw `IllegalStateException` on startup in `prod`/`production` profiles if live Cloud Firestore is not initialized.

## Remaining Security Recommendations
- Wrap `AssetOrder` and `FieldCost` concurrent mutations in Firestore transactions with `expectedVersion` checks when moving to high-concurrency production traffic.
- Deploy updated `firestore.rules` to staging only after explicit operator authorization and verify live `OBSERVER` denials.
