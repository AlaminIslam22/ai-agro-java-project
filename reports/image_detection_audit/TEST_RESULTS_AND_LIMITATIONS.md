# AgroAI — Test Results & Limitations

## Safe Non-Destructive Tests Executed in Phase 5

### 1. FastAPI Disease Detection Pytest Suite
Command:
```powershell
& "D:\agro-ai-java-project\ai-service\.venv\Scripts\python.exe" -m pytest "D:\agro-ai-java-project\ai-service\tests\test_disease_detection.py" -v --tb=short
```
- **Exit code:** `0`
- **Result:** **`10 passed, 1 warning in 1.97s`**
- Tests passed:
  - `test_real_tflite_model_and_class_mapping_loaded`
  - `test_letterbox_preprocessing_preserves_aspect_ratio_and_0_255_float32`
  - `test_healthy_class_detection_covers_healthy_and_rice_normal`
  - `test_real_inference_on_valid_jpeg_and_png[.jpg-image/jpeg]`
  - `test_real_inference_on_valid_jpeg_and_png[.png-image/png]`
  - `test_availability_and_multipart_endpoint_with_real_model`
  - `test_empty_and_undersized_images_are_rejected`
  - `test_service_fails_closed_when_class_mapping_is_corrupt`
  - `test_all_94_class_mappings_and_healthy_partition`
  - `test_concurrent_predict_is_thread_safe_and_deterministic`

### 2. Frontend Disease UI Tests (Verified in Phase 1–3)
- `DiseaseDetectionCard.test.ts` (`10/10`), `LeafDiseaseProcessingCard.test.ts` (`3/3`), `monitoringService.test.ts` (`23/23`), `CrossFieldHistoryIsolation.test.tsx` (`6/6`).

## Limitations / Not Executed

- **Live FastAPI HTTP server (`:8000`):** **BLOCKED** (not running during this audit).
- **Live end-to-end authenticated leaf upload → disease prediction → Firestore persistence:** **BLOCKED** (FastAPI stopped + requires owner sign-in).
- **Independent real-plant accuracy benchmark of Su 0.1 and V3.1:** **NOT VERIFIED** (raw external datasets not present locally; no datasets downloaded per safety rules).
