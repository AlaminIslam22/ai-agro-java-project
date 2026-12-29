# AgroAI — Image Preprocessing Audit

## Active Pipeline (`ai-service/app/services/disease_detection_service.py:39–91`)

| Step | Actual Implementation | Verified? |
|---|---|---|
| Empty / size check | Rejects empty bytes or `> 8 MiB` (`settings.MAX_IMAGE_BYTES`) | **VERIFIED** |
| Format / MIME sniff | Magic-byte PNG/JPEG check (`_sniff_format`), rejects mismatch | **VERIFIED** |
| Decode library | `cv2.imdecode(np.frombuffer(..., uint8), cv2.IMREAD_COLOR)` (handles EXIF orientation in modern OpenCV) | **VERIFIED** |
| Dimension check | `min(w,h) >= 64`, `max(w,h) <= 10000`, `w*h <= 40,000,000` (backend enforces stricter `16,000,000` px) | **VERIFIED** |
| Color conversion | `cv2.cvtColor(bgr, cv2.COLOR_BGR2RGB)` → **RGB** | **VERIFIED** |
| Blank-image guard | Rejects uniform images where `np.std(rgb) < 2.0` (`BLANK_IMAGE`, HTTP `422`) | **VERIFIED** |
| Resize & padding | Aspect-ratio-preserving **letterbox** to `224×224`, centered on `RGB(128,128,128)` canvas; `INTER_AREA` downscale / `INTER_LINEAR` upscale | **VERIFIED** |
| Dtype & range | `float32`, **`[0, 255]`** (no `/255` division — rescaling & EfficientNetB0 normalization are embedded inside the TFLite graph) | **VERIFIED** |
| Tensor shape & layout | `(1, 224, 224, 3)` NHWC | **VERIFIED** |

## Identified Preprocessing Risks

1. **Resize-policy mismatch risk (Active Su 0.1 model):** **RISK IDENTIFIED**
   - `conversion_report.json:32` says `"application_resize": "EXIF orientation, then bilinear resize to 224x224"`, while `disease_detection_service.py:76–88` uses **letterbox padding with RGB(128,128,128)**.
   - `conversion_report.json:108` explicitly states: `"No original plant validation images or training resize policy are present in the workspace."`
2. **Standalone `v3_1` `app.py:20` preprocessing difference:**
   - Uses `PIL.Image.open(...).convert('RGB').resize((224,224))` (direct stretch, no EXIF transpose, no letterbox) → float32 `[0, 255]`, no `/255`.
3. **Java `ImageIO.write` re-encoding (`ImageValidationService.java:74`):**
   - Re-encodes uploaded JPEGs/PNGs before storing/sending to FastAPI, which strips EXIF orientation tags — potentially rotating phone photos taken in portrait mode unless orientation was applied before re-encoding! **RISK IDENTIFIED**
