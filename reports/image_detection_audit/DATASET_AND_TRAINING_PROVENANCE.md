# AgroAI — Dataset & Training Provenance

- **Rule honored:** No datasets were downloaded, extracted, restored, or trained.

## 1. Active Model (`crop_disease_model.tflite`, Su 0.1)

- `ai-service/app/models/disease/conversion_report.json:108` explicitly states:
  `"No original plant validation images or training resize policy are present in the workspace."`
- Dataset list, license records, train/val/test split files, duplicate-removal logs, and augmentation recipes for **Su 0.1** are **NOT VERIFIED / UNAVAILABLE** in this repository.

## 2. Standalone Models in `ai-service/models/disease_detection/`

Verified metadata presence across the 7 folders:
- `v2_5` (`deployment_package_26class_20261221_v2`): records `manifest_rows`, `split`, `group_leakage`, `sha_leakage`, `validation`, `test` in `metadata.json`.
- `v2_6` (`v2_6_94class_20261221_v2`): records `licenses`, `veghealth14`, `validation`, `test` in `metadata.json`.
- `v2_7_a` (`v2_7_a_flat94_fieldaug_2026-12-24_v1`): records `manifest`, `splits`, `augmentation`, `class_balancing`, `seed` in `metadata.json`.
- `v2_8`: records `rows`, `train`, `val`, `locked_excluded` (Rice/Tomato hierarchical).
- `v2_9`: records `unknown_test`, `tricrop_locked_reserve`, `copallin_rice_test`.
- `v3_0` & `v3_1`: `v3_1/metadata.json` records:
  - `locked_reserves_training_use: false`, `external94_use: false`
  - Caveats: `"Copallin actual extracted test n=790 vs metadata 965"`, `"v2.9 unknown test resolved 762/1043 final only"`, `"COCO non-leaf license-filtered; Wikimedia 220 excluded"`.
- **Historical context not verified on disk in this audit:** Full raw image archives (RiceLeafDiseaseBD, Tomato, Mango, Potato NO-GO dataset, V3.2 10,468-row cache) are **outside this Git repository** and were not accessed.

**Verification Status:** **PARTIALLY VERIFIED** (metadata present for standalone models; absent for active Su 0.1 model; raw datasets external/unavailable).
