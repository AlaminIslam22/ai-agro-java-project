# AgroAI — End-to-End Inference Flow

```mermaid
flowchart LR
    U[User Uploads Leaf Image] --> FE[UploadCropImagePage.tsx]
    FE -->|"POST /images (multipart)"| SBC[FieldMonitoringController.java]
    SBC --> CIS[CropImageService.java + ImageValidationService.java]
    CIS -->|"Sanitized PNG/JPEG"| ST[ImageStorage: R2 / GCS / Local]
    FE -->|"POST /disease-analyses"| DAS[DiseaseAnalysisService.java]
    DAS -->|"aiClient.inferDisease(bytes, contentType)"| AIC[AiInferenceClient.java]
    AIC -->|"POST /api/v1/inference/disease + X-AI-Service-Key"| FAP[inference.py]
    FAP --> DDS[disease_detection_service.py]
    DDS --> PRE[preprocess_leaf_image: RGB 224x224 Letterbox]
    PRE --> TFL[ai_edge_litert Interpreter: crop_disease_model.tflite]
    TFL --> POST[Top-3 Softmax + Healthy Check + 0.45 Warning]
    POST --> DAS
    DAS -->|"Save ai_analysis_results + link field_images"| FS[(Cloud Firestore)]
    DAS -->|"Optional async"| RES[DiseaseResearchService.java]
    FS --> UI[DiseaseDetectionDetailsPage.tsx / AnalysisResultPage.tsx]
```

## Exact Component & Endpoint Trace

1. **Frontend Selection & Validation** — `frontend/src/pages/UploadCropImagePage.tsx` calls `validateCropImageFile(file)` and `monitoringService.uploadImage()` (`POST /api/v1/farms/{farmId}/fields/{fieldId}/monitoring/images`, `category: 'LEAF'`, `destination: 'Disease Detection'`).
2. **Backend Image Validation & Storage** — `FieldMonitoringController.java:66` → `CropImageService.upload()` / `ImageValidationService.validateAndSanitize()`:
   - Checks max `8 MiB` (`MAX_BYTES`), `.png`/`.jpg`/`.jpeg` extension, ImageIO magic format, MIME match, dimensions (`64–10000 px`, `≤ 16 MP`), re-encodes via `ImageIO.write` to strip metadata, computes SHA-256, persists to `ImageStorage` and `field_images` collection.
3. **Analysis Submission** — `FieldMonitoringController.java:151` (`POST /disease-analyses`) → `DiseaseAnalysisService.submit()`:
   - Enforces `authorization.requireWriteAccess(farmId, fieldId, uid)`, supports idempotency key, creates `ai_analysis_results` record (`PENDING` → `PROCESSING`), supports synchronous or virtual-thread async execution.
4. **Backend → FastAPI Call** — `AiInferenceClient.inferDisease()` (`AiInferenceClient.java:77–91`):
   - `POST {baseUrl}/api/v1/inference/disease` with raw image bytes, `Content-Type`, `X-AI-Service-Key`, and `X-Request-Id`. Connect/read timeout: `20,000 ms` (`application.yml:41`).
5. **FastAPI Endpoint & Auth** — `ai-service/app/api/v1/endpoints/inference.py:57–106`:
   - Verifies `X-AI-Service-Key` via constant-time `hmac.compare_digest` (`require_backend_key`), accepts multipart or raw stream, enforces `MAX_IMAGE_BYTES` (`8 MiB`), verifies magic bytes (`_sniff_format`), runs `service.predict` in a worker thread via `anyio.to_thread.run_sync`.
6. **Preprocessing & TFLite Inference** — `ai-service/app/services/disease_detection_service.py`:
   - Decodes via `cv2.imdecode`, converts BGR → RGB, rejects blank/uniform frames (`std < 2.0`), letterbox-resizes to `224×224` with `RGB(128,128,128)` padding, casts to `float32` `[0, 255]`.
   - Thread-safe `_lock` guards `set_tensor` → `invoke()` → `get_tensor`.
   - Validates finite softmax summing to `1.0 ± 0.02`. Returns top-1, `topPredictions` (top-3), `alternatives` (`ranked[1:3]`), `isHealthy`, and warnings.
7. **Persistence & Async Research** — `DiseaseAnalysisService.applyValidatedResult()` validates non-mock, non-null fields, updates `ai_analysis_results` and links `field_images`. On `COMPLETED`, optionally triggers `DiseaseResearchService.triggerAsync()`.

**Verification Status:** **VERIFIED** (end-to-end source trace). Live FastAPI HTTP call **BLOCKED** (port `8000` not running).
