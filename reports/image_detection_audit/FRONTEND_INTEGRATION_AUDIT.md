# AgroAI — Frontend Integration Audit

## Key Components Traced

- **`frontend/src/pages/UploadCropImagePage.tsx`** — Field selection (scoped to `activeFarm`), file picker, `validateCropImageFile()`, preview via `URL.createObjectURL()`, uploads with `category: 'LEAF'`, `destination: 'Disease Detection'`, redirects to `/dashboard/ai/processing/{imageId}?fieldId=...`.
- **`frontend/src/services/monitoringService.ts`** — Calls `POST /images`, `POST /disease-analyses`, `GET /disease-availability` (30 s client cache), and `GET /disease-analyses/latest`.
- **`frontend/src/pages/DiseaseDetectionDetailsPage.tsx`**, **`AnalysisResultPage.tsx`**, **`DiseaseDetectionCard.tsx`**, **`LeafDiseaseProcessingCard.tsx`** — Render `predictedClass`/`diseaseName`, `confidence` / `confidenceScore`, `isHealthy`, `topPredictions` (top-3), `limitations`, uploaded image preview (via authenticated Blob fetch `useAuthenticatedImage.ts`), and research advisory.

## Schema & Safety Verification

- **Backend ↔ Frontend field alignment:** **VERIFIED** — `DiseaseAnalysisService.applyValidatedResult()` emits `predictedClass`, `diseaseName`, `predictedClassId`, `classIndex`, `confidenceScore`, `confidence`, `confidenceSemantics`, `isHealthy`, `topPredictions`, `alternatives`, `modelName`, `modelVersion`, `preprocessingVersion`, `limitations`, `isMock: false`.
- **No fabricated/demo predictions found:** When backend returns `MODEL_UNAVAILABLE` or `FAILED`, the UI surfaces error/unavailable status rather than fake disease labels.
- **UI Warning / Risk:** **RISK IDENTIFIED** — Because the active 94-class model cannot reject non-leaf images, any high softmax score on an unrelated photo is displayed as a confidence percentage unless the user notices the disclaimer/limitations text.
