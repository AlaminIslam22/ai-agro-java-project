# AgroAI — Image Disease Detection Executive Summary

- **Date:** 2026-12-30
- **Scope:** Audit-only (zero code, model, preprocessing, API, or database changes)
- **Branch:** `main` (Phase 1–4 uncommitted work preserved)

## Key Discovery: Two Separate Model Generations Exist in This Repository

1. **ACTIVE (Wired into FastAPI `ai-service/app/` on `main`):**
   - **Model:** `crop_disease_model.tflite` (**Su 0.1**, `16,523,924` bytes, float32 TFLite)
   - **Location:** `ai-service/app/models/disease/` (`conversion_report.json`, `class_names.json`, `crop_disease_model.tflite`)
   - **Architecture:** Single flat **94-class** EfficientNetB0-family softmax classifier (`(1, 224, 224, 3)` float32 `[0, 255]`, embedded `1/255` rescale + EfficientNetB0 normalization)
   - **Unknown rejection:** **NONE.** Always returns the top-1 class across 94 classes; below `DISEASE_MIN_CONFIDENCE = 0.45` it only appends a low-confidence warning message.
   - **Ensemble:** **NO** (single TFLite model).

2. **UNWIRED / STANDALONE (`ai-service/models/disease_detection/`):**
   - **7 standalone model folders** exist on disk (including **`v3_1_hier_unknown_rejection_rice_tomato_2026-12-24_v1`**), each with its own `.keras`/`.tflite` and standalone `app.py` (`/predict`).
   - **NOT wired** into `ai-service/app/main.py` or Spring Boot `AiInferenceClient.java` on `main`.
   - `v3.1` is a **hierarchical Rice/Tomato model** with separate **gate (`known`/`unknown`), crop (`Rice`/`Tomato`/`Unknown`), rice (3 classes), and tomato (3 classes)** heads, threshold `0.26049057063460507`, marked `"website_usable": true`, **`"production_ready": false`** in its own `metadata.json`.

## Headline Audit Statuses

| Area | Status |
|---|---|
| End-to-end pipeline code trace | **VERIFIED** |
| Active FastAPI unit tests (`test_disease_detection.py`) | **VERIFIED** (`10/10` passed in `1.97 s`) |
| Active model unknown/non-leaf rejection | **RISK IDENTIFIED** (no gate/OOD rejection; always predicts top-1 of 94 classes) |
| Active model resize parity (`letterbox` vs training) | **RISK IDENTIFIED** (`conversion_report.json` notes no original resize policy present) |
| Active model real-plant test metrics | **NOT VERIFIED** (only synthetic black/mid-gray/seeded-rgb parity probes in `conversion_report.json`) |
| V3.1 live integration on `main` | **NOT WIRED** (standalone package only) |
| Live FastAPI server on port `8000` | **BLOCKED** (not running during this audit) |
