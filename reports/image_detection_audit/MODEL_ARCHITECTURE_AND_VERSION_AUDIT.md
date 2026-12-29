# AgroAI — Model Architecture & Version Audit

## 1. Active Model Wired Into `ai-service/app/` (`main` Branch)

| Property | Verified Value | Evidence |
|---|---|---|
| Folder | `ai-service/app/models/disease/` | `config.py:20` |
| Artifact | `crop_disease_model.tflite` (`16,523,924` bytes) | directory listing |
| Model name / version | `crop_disease_model` / **Su 0.1** (`su-0.1-tflite`) | `conversion_report.json:2` |
| Runtime | `ai_edge_litert.interpreter` (CPU, `TFLITE_NUM_THREADS=4`) | `disease_detection_service.py:165–174`, `config.py:36` |
| Input tensor | `(1, 224, 224, 3)`, `float32`, RGB, `[0, 255]` | `conversion_report.json:6–16` |
| Embedded layers | `rescaling (1/255)` + `EfficientNetB0 normalization_1` | `conversion_report.json:17–31` |
| Output tensor | `(1, 94)`, `float32`, 94-way softmax | `conversion_report.json:33–39` |
| Crop / gate / unknown heads | **None** | Single flat 94-class head |
| Ensemble | **No** (single model) | `disease_detection_service.py` |
| Low-confidence warning | `DISEASE_MIN_CONFIDENCE = 0.45` (warning only, no rejection) | `config.py:37`, `disease_detection_service.py:255–260` |

## 2. Seven Standalone Models in `ai-service/models/disease_detection/` (NOT Wired Into `main`)

| Folder | Model ID | Classes / Structure | Threshold | Status on `main` |
|---|---|---|---|---|
| `deployment_package_26class_20261221_v2` | `v2_5_26class_gpu_finetune_20261221_v1` | 26-class flat | None | Standalone / unwired |
| `v2_6_94class_20261221_v2` | `v2_6_94class_20261221_v2` | 94-class flat | None | Standalone / unwired |
| `v2_7_a_flat94_fieldaug_2026-12-24_v1` | `v2_7_a_flat94_fieldaug_2026-12-24` | 94-class flat (field aug) | None | Standalone / unwired |
| `v2_8_hier_priority_rice_tomato_2026-12-24_v2` | `v2_8_hier_priority_rice_tomato_2026-12-24` | Hierarchical Rice/Tomato | None | Base graph for v3.1 (unwired) |
| `v2_9_hier_unknown_rejection_rice_tomato_2026-12-24_v1` | `v2_9_hier_unknown_rejection_rice_tomato_2026-12-24_v1` | Hierarchical + unknown | `0.716353...` | Standalone / unwired |
| `v3_0_hier_unknown_rejection_rice_tomato_2026-12-24_v1` | `v3.0` | Hierarchical + gate (feature-shift bug noted in v3.1 metadata) | `0.046906...` | Superseded / unwired |
| `v3_1_hier_unknown_rejection_rice_tomato_2026-12-24_v1` | `v3.1` (`16,797,796` bytes TFLite) | 4 heads: `gate` (`known`/`unknown`), `crop` (`Rice`/`Tomato`/`Unknown`), `rice` (3), `tomato` (3) | `0.26049057063460507` | Standalone (`website_usable: true`, `production_ready: false`) / unwired |

## 3. Historical Claims vs Verified Reality

- The prompt's historical notes (`v3_1`, threshold `0.26049057063460507`, 224×224 RGB float32 `[0,255]`, `gate`/`crop`/`rice`/`tomato` heads) **match `ai-service/models/disease_detection/v3_1_hier_unknown_rejection_rice_tomato_2026-12-24_v1/` exactly**.
- **Critical discrepancy:** On the current `main` branch, **none** of those 7 folders are loaded by `ai-service/app/main.py`. The live FastAPI service loads **`crop_disease_model.tflite` (Su 0.1, 94-class flat)**.
- Note: `ModelRegistry` (`ai-service/app/core/model_registry.py`) also exists for `.keras`/`.h5` SHA-256-verified models, but `inference.py` uses `DiseaseDetectionService` directly.

**Verification Status:** **VERIFIED** from source code, `conversion_report.json`, and all 7 `metadata.json` files.
