# AgroAI — Annual Farm Audit Report Design

## Reporting Period Rules
- Each audit belongs to exactly one `farmId` and one `reportingYear` (2000–2100).
- Current default basis: **`CALENDAR_YEAR_UTC`** (`YYYY-01-01` through `YYYY-12-31`), recorded explicitly on every audit document (`periodBasis`).

## Calculation Rules
- **Operational Costs:** Sum of all non-deleted `FieldCost` entries whose `costDate` falls within the reporting period, computed with `BigDecimal` (scale 2, `HALF_UP`, default `BDT`).
- **Asset Requests vs. Expenses:** Asset requests are tracked strictly by **quantity** (`requested`, `approved`, `supplied`, `received`, `notReceived`, `returned`, `outstanding`). A requested asset is **never** counted as an expense unless a separate `FieldCost` transaction is recorded.
- **Status Filtering:**
  - `CANCELLED` and `REJECTED` orders contribute `0` to `approved`, `supplied`, and `outstanding` quantities.
  - `REJECTED` orders contribute `0` to `received` and `notReceived` quantities.
  - `returned` quantities are tracked separately from `received`.

## Lifecycle & Immutability
- `DRAFT` → `FINALIZED` (Owner only; sets `finalizedAt` and `finalizedBy`).
- Adding new costs or orders after finalization does **not** alter a finalized snapshot.
- `FINALIZED` → `REOPENED` requires a non-blank reason (Owner only).
- **Amendments** (`POST .../amend`) require a non-blank reason and always create a **new versioned document** (`audit-<farmId>-<year>-v<N>`) referencing `previousAuditId`, preserving every historical version permanently.
