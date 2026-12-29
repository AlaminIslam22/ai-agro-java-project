# AgroAI Phase 4 — Firestore Index Changelog

- **Date:** 2026-12-29
- **Files Modified:** **None** (`firestore.indexes.json` required **zero** edits because all required indexes are already accurately defined and duplicate-free).

## Existing Index Inventory (`firestore.indexes.json`)

Validated via Node JSON/duplicate check:
- **Valid JSON:** `true`
- **Total composite indexes:** `26`
- **Duplicate definitions:** `0`
- **Field overrides:** `0`

| Collection Group | Index Count | Matches Backend Queries |
|---|---:|---|
| `public_farms` | **8** | YES — base `(status ASC, visibility ASC, registeredAt DESC, __name__ DESC)` + all 7 `division` / `district` / `activeCropTypes CONTAINS` combinations |
| `notification_outbox` | **1** | YES — `(status ASC, nextAttemptAtEpochMs ASC, __name__ ASC)` |
| `notifications` | 2 | Preserved untouched |
| `ai_analysis_results` | 4 | Preserved untouched |
| `field_upload_history` | 3 | Preserved untouched |
| `soil_telemetry` | 2 | Preserved untouched |
| `field_activity` | 2 | Preserved untouched |
| `disease_research_reports` | 2 | Preserved untouched |
| `field_images` | 1 | Preserved untouched |
| `irrigation_plans` | 1 | Preserved untouched |

## Preservation Proof

- Zero existing index entries were removed, reordered, or altered.
- `firebase.json` still maps `firestore.rules` → `firestore.rules` and `firestore.indexes` → `firestore.indexes.json`.
- `.firebaserc` still maps `default` and `production` → `agroai-production-v2`, `legacy` → `agroai-dev`.
