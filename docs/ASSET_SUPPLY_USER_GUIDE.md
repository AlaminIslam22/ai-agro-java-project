# AgroAI — Asset Supply & Field Cost User Guide

## For Farmers
1. Open your assigned field's **Field Dashboard** (`/farmer/fields/:fieldId/overview`).
2. Click **Asset Supply** (blue card) to browse all **9 agricultural asset categories**:
   - Land & Infrastructure
   - Agricultural Machinery & Equipment
   - Irrigation & Water Management
   - IoT & Smart Farming
   - Seeds, Fertilizers & Agricultural Inputs
   - Livestock & Poultry
   - Harvesting & Storage
   - Transportation
   - Safety & Maintenance
3. Search or filter by category, click multiple asset cards to select them, then click **Continue**.
4. Set **quantity**, **unit**, optional item note, **priority** (`NORMAL` / `URGENT`), and optional required date.
5. Click **Submit Asset Request**. Every submission creates a unique, field-isolated order ID (`ORD-XXXXXXXX`).
6. Open **Asset Orders** to track live status (`PENDING` → `APPROVED` → `PROCESSING` → `PARTIALLY_SENT` → `SENT` / `CANCELLED` / `REJECTED`).
7. When the Owner marks items `PARTIALLY_SENT` or `SENT`, confirm each item as:
   - **Received**
   - **Not Received** *(explanatory note required)*
   - **Returned** *(explanatory note required)*
8. Click **Field Costs** (green card) on the Field Dashboard to record, edit, or soft-delete operational costs in **BDT (৳)** with automatic category-wise and monthly summaries.

## For Farm Owners
1. Open **Asset Requests** (`/dashboard/asset-requests`) from the sidebar to review requests across your authorized farms.
2. Approve, reject, mark as processing, record **partial supply quantities**, mark as **sent**, or cancel requests with optional update messages.
3. Open **Annual Audit Report** (`/dashboard/annual-audit` or `/dashboard/farms/:farmId/annual-audit`) to:
   - Select a reporting year
   - Generate a `DRAFT` snapshot
   - Finalize the snapshot (`FINALIZED`)
   - Reopen (`REOPENED`) or create a new versioned **Amendment** (`AMENDED`) with a required reason while keeping prior finalized snapshots untouched.
