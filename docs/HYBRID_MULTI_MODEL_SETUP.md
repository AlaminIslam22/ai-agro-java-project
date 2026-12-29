# AgroAI Hybrid Multi-Model Disease Detection Setup Guide

This guide covers local and production configuration for the extensible hybrid disease-detection pipeline combining **Su 0.1** and **AgroAI V2.6** without modifying either model's weights, class order, or preprocessing contract.

## 1. Model Artifact Locations

- **Su 0.1 (Model A — preserved untouched):**
  - `ai-service/app/models/disease/crop_disease_model.tflite`
  - `ai-service/app/models/disease/class_names.json`
  - `ai-service/app/models/disease/conversion_report.json`
- **AgroAI V2.6 (Model B — primary float32 TFLite only):**
  - `ai-service/models/disease_detection/v2_6_94class_20261221_v2/model_float32.tflite`
  - `ai-service/models/disease_detection/v2_6_94class_20261221_v2/class_names.json`
  - `ai-service/models/disease_detection/v2_6_94class_20261221_v2/metadata.json`
  - *Note:* `model_dynamic_range.tflite` is intentionally **not** used.

## 2. Environment Variables

### FastAPI (`ai-service/.env`)
| Variable | Default | Purpose |
|---|---|---|
| `AGROAI_AI_SERVICE_KEY` | *(required)* | Shared secret validated via `X-AI-Service-Key` |
| `AGROAI_DISEASE_MODEL_DIR` | `ai-service/app/models/disease` | Su 0.1 artifact directory |
| `AGROAI_V26_MODEL_DIR` | `ai-service/models/disease_detection/v2_6_94class_20261221_v2` | AgroAI V2.6 artifact directory |
| `AGROAI_DISEASE_MIN_CONFIDENCE` | `0.45` | Su 0.1 low-confidence warning threshold |
| `AGROAI_V26_MIN_CONFIDENCE` | `0.70` | V2.6 provisional low-confidence threshold |
| `AGROAI_TFLITE_NUM_THREADS` | `4` | CPU threads per TFLite interpreter |

### Spring Boot (`backend`)
| Variable | Local Default | Production |
|---|---|---|
| `AGROAI_AI_SERVICE_BASE_URL` | `http://localhost:8000` | Private/internal FastAPI HTTPS URL |
| `AGROAI_AI_SERVICE_KEY` | *(from env)* | Rotated secret matching FastAPI |

### React Frontend (`frontend`)
| Variable | Local Default | Production |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:8080/api/v1` | Deployed Spring Boot API URL |

*Never expose `AGROAI_AI_SERVICE_KEY` or the FastAPI URL directly to the browser.*

## 3. Starting Services & Verifying

```powershell
# 1. Start FastAPI AI Service
Set-Location D:\agro-ai-java-project\ai-service
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000

# 2. Start Spring Boot Backend
Set-Location D:\agro-ai-java-project\backend
.\run-local.ps1

# 3. Run Frontend Dev Server
Set-Location D:\agro-ai-java-project\frontend
pnpm run dev
```

## 4. API Endpoints

- **Preserved legacy endpoints (unchanged):**
  - FastAPI: `GET /api/v1/inference/availability`, `POST /api/v1/inference/disease`
  - Spring Boot: `GET /api/v1/farms/{farmId}/fields/{fieldId}/monitoring/disease-availability`, `POST /api/v1/farms/{farmId}/fields/{fieldId}/monitoring/disease-analyses`
- **New hybrid endpoints:**
  - FastAPI: `GET /api/v1/inference/models`, `POST /api/v1/inference/disease/hybrid`
  - Spring Boot: `GET /api/v1/farms/{farmId}/fields/{fieldId}/monitoring/disease-models`, `POST /api/v1/farms/{farmId}/fields/{fieldId}/monitoring/disease-analyses/hybrid`

## 5. Adding Future Models (e.g., V3.1 / V4.0)

Implement the `DiseaseModelAdapter` protocol in `ai-service/app/services/disease_adapters.py` and register it inside `get_hybrid_registry()` in `ai-service/app/api/v1/endpoints/inference.py`. Existing adapters remain isolated.
