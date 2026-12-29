# AgroAI — API, Security & Error Handling Audit

| Control | Implementation | Status |
|---|---|---|
| User authentication & farm/field RBAC | `authorization.requireWriteAccess(farmId, fieldId, uid)` / `requireReadAccess` (`DiseaseAnalysisService.java:99, 297, 314`) | **VERIFIED** |
| Backend → FastAPI service auth | `X-AI-Service-Key` verified with constant-time `hmac.compare_digest` (`inference.py:25–30`) | **VERIFIED** |
| Fail-closed when key unset | Backend throws `"AI service authentication is not configured"`; FastAPI returns HTTP `503` | **VERIFIED** |
| File size limit | Frontend `validateCropImageFile`, Spring Boot `MAX_BYTES = 8 MiB` (`application.yml` multipart `9MB`), FastAPI `MAX_IMAGE_BYTES = 8 MiB` (`413`) | **VERIFIED** |
| Format / MIME validation | Extension + ImageIO magic decode + MIME match + re-encode (backend); `_sniff_format` PNG/JPEG magic bytes (FastAPI) | **VERIFIED** |
| Malformed / blank images | Rejected with HTTP `422` (`CORRUPTED_IMAGE`, `INVALID_IMAGE_DIMENSIONS`, `BLANK_IMAGE`) | **VERIFIED** |
| Timeouts | `RestTemplate` connect/read: `20 s` inference, `5 s` availability, `110 s` research (`application.yml:40–42`, `AiInferenceClient.java`) | **VERIFIED** |
| Availability caching | `15 s` backend cache (`AiInferenceClient.java:56`) + `30 s` frontend cache (`monitoringService.ts:29`) | **VERIFIED** |
| Permanent vs temporary image storage | Validated image bytes are stored **permanently** under `storageKey` (`crop_images` namespace) via `ImageStorage` (R2 / GCS / Local) and linked by `imageStorageKey` in `ai_analysis_results` | **VERIFIED** |
| Mock / fake prediction guard | `DiseaseAnalysisService.applyValidatedResult()` rejects `is_mock: true` and contradictory unavailable responses | **VERIFIED** |
| Prediction history isolation | Scoped by both `farmId` and canonical `fieldId`; cross-field lookup throws `FieldNotFoundException` | **VERIFIED** |
| EXIF stripping risk | `ImageIO.write` re-encoding strips EXIF orientation tags before FastAPI sees the image | **RISK IDENTIFIED** |
| FastAPI server reachability | Port `8000` is currently stopped locally | **BLOCKED** |
