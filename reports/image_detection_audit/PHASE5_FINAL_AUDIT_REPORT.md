# AgroAI Phase 5 — Final Image Disease Detection Audit Report

- **Date:** 2026-12-30
- **Branch:** `main` (strictly audit-only; zero code/model/DB/config changes; no commits/pushes/deploys)

## Status Summary

| Category | Status |
|---|---|
| Complete frontend → Spring Boot → FastAPI pipeline trace | **VERIFIED** |
| Active model identity (`crop_disease_model.tflite`, Su 0.1, 94-class flat) | **VERIFIED** |
| Presence of 7 standalone model folders (`v2_5`..`v3_1`) | **VERIFIED** (unwired on `main`) |
| `test_disease_detection.py` (`10/10` passed) | **VERIFIED** |
| API auth (`X-AI-Service-Key`), RBAC, size/MIME limits, fail-closed errors | **VERIFIED** |
| Preprocessing mismatch risk (letterbox vs training bilinear + Java EXIF strip) | **RISK IDENTIFIED** |
| Lack of unknown/non-leaf rejection in active 94-class model | **RISK IDENTIFIED** |
| Active model real-plant accuracy & calibration metrics | **NOT VERIFIED** |
| Standalone `v3.1` independent dataset re-evaluation | **NOT VERIFIED** |
| Live FastAPI `:8000` HTTP inference smoke test | **BLOCKED** |

## Prioritized Recommended Next Steps (Do Not Implement Until Approved)

1. Decide which model should be canonical on `main`: keep the 94-class Su 0.1 model **with** a Stage-0 leaf/non-leaf validator, OR integrate `v3_1` (Rice/Tomato with gate rejection) through an adapter matching `/api/v1/inference/disease`.
2. Preserve EXIF orientation in `ImageValidationService.java` before `ImageIO.write` re-encoding.
3. Verify exact training-time resize policy (letterbox vs stretch) for the chosen model against a held-out real-plant validation set.
4. Add a Stage-0 binary leaf-suitability filter to block aerial canopies and non-leaf photos before disease classification.
