import hmac
from functools import lru_cache

import anyio
from fastapi import APIRouter, Header, HTTPException, Request

from app.core.config import settings
from app.core.image_preprocessing import ImageValidationError, PreprocessorUnavailable, _sniff_format
from app.schemas.hybrid_inference import HybridInferenceResponse, ModelRegistryResponse, PredictionMode
from app.schemas.inference import InferenceResponse, ModelAvailability
from app.services.disease_adapters import AgroAIV26Adapter, Su01Adapter
from app.services.disease_detection_service import (
    PREPROCESSING_VERSION,
    TARGET_HEIGHT,
    TARGET_WIDTH,
    DiseaseDetectionService,
)
from app.services.hybrid_disease_registry import HybridModelRegistry

router = APIRouter()


@lru_cache(maxsize=1)
def get_disease_service() -> DiseaseDetectionService:
    return DiseaseDetectionService(settings.DISEASE_MODEL_DIR)


@lru_cache(maxsize=1)
def get_hybrid_registry() -> HybridModelRegistry:
    return HybridModelRegistry([
        Su01Adapter(get_disease_service()),
        AgroAIV26Adapter(settings.V26_MODEL_DIR),
    ])


def require_backend_key(value: str | None) -> None:
    configured = settings.AI_SERVICE_KEY
    if not configured:
        raise HTTPException(status_code=503, detail={"code": "AI_SERVICE_AUTH_NOT_CONFIGURED"})
    if value is None or not hmac.compare_digest(value, configured):
        raise HTTPException(status_code=401, detail={"code": "AI_SERVICE_UNAUTHORIZED"})


@router.get("/availability", response_model=ModelAvailability)
def get_availability(x_ai_service_key: str | None = Header(default=None)) -> ModelAvailability:
    require_backend_key(x_ai_service_key)
    service = get_disease_service()
    if not service.available:
        return ModelAvailability(
            available=False,
            status="MODEL_UNAVAILABLE",
            error_code=service.error_code or "MODEL_UNAVAILABLE",
            message=service.error_message or "Disease detection model is unavailable.",
        )
    return ModelAvailability(
        available=True,
        status="AVAILABLE",
        model_name=service.model_name,
        model_version=service.model_version,
        class_count=len(service.labels),
        input_width=TARGET_WIDTH,
        input_height=TARGET_HEIGHT,
        input_color="RGB",
        normalization="EMBEDDED_RESCALE_1_255_AND_EFFICIENTNETB0_NORM",
        preprocessing_version=PREPROCESSING_VERSION,
        message="Pretrained TFLite crop disease model and 94-class mapping are loaded and ready.",
    )


@router.post("/disease", response_model=InferenceResponse)
async def infer_disease(
    request: Request,
    x_ai_service_key: str | None = Header(default=None),
) -> InferenceResponse:
    require_backend_key(x_ai_service_key)

    content_type = request.headers.get("content-type", "").split(";")[0].strip().lower()
    if content_type.startswith("multipart/form-data"):
        form = await request.form()
        upload = form.get("file")
        if upload is None or not hasattr(upload, "read"):
            raise HTTPException(status_code=422, detail={"code": "EMPTY_IMAGE", "message": "Multipart field 'file' is required"})
        image_bytes = await upload.read()
        if len(image_bytes) > settings.MAX_IMAGE_BYTES:
            raise HTTPException(status_code=413, detail={"code": "IMAGE_TOO_LARGE"})
        declared = (getattr(upload, "content_type", "") or "").split(";")[0].strip().lower()
    else:
        chunks = []
        size = 0
        async for chunk in request.stream():
            size += len(chunk)
            if size > settings.MAX_IMAGE_BYTES:
                raise HTTPException(status_code=413, detail={"code": "IMAGE_TOO_LARGE"})
            chunks.append(chunk)
        image_bytes = b"".join(chunks)
        declared = content_type

    try:
        actual_type = _sniff_format(image_bytes)
    except ImageValidationError as exc:
        raise HTTPException(status_code=422, detail={"code": exc.code, "message": str(exc)}) from exc

    if declared not in ("", "application/octet-stream", actual_type):
        raise HTTPException(status_code=422, detail={"code": "CONTENT_TYPE_MISMATCH"})

    service = get_disease_service()
    if not service.available:
        return service.unavailable_response()

    try:
        return await anyio.to_thread.run_sync(service.predict, image_bytes, actual_type)
    except ImageValidationError as exc:
        raise HTTPException(status_code=422, detail={"code": exc.code, "message": str(exc)}) from exc
    except PreprocessorUnavailable as exc:
        raise HTTPException(status_code=503, detail={"code": "PREPROCESSOR_UNAVAILABLE", "message": str(exc)}) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail={"code": "INFERENCE_FAILED", "message": "Model inference failed"}) from exc


@router.get("/models", response_model=ModelRegistryResponse)
def list_disease_models(x_ai_service_key: str | None = Header(default=None)) -> ModelRegistryResponse:
    require_backend_key(x_ai_service_key)
    return get_hybrid_registry().list_models()


@router.post("/disease/hybrid", response_model=HybridInferenceResponse)
async def infer_disease_hybrid(
    request: Request,
    mode: PredictionMode = "AUTO_DUAL",
    model_id: str | None = None,
    selected_crop: str | None = None,
    x_ai_service_key: str | None = Header(default=None),
) -> HybridInferenceResponse:
    require_backend_key(x_ai_service_key)

    content_type = request.headers.get("content-type", "").split(";")[0].strip().lower()
    req_mode: str = request.query_params.get("mode", mode)
    req_model_id: str | None = request.query_params.get("model_id", model_id)
    req_crop: str | None = request.query_params.get("selected_crop", selected_crop)

    if content_type.startswith("multipart/form-data"):
        form = await request.form()
        upload = form.get("file")
        if upload is None or not hasattr(upload, "read"):
            raise HTTPException(status_code=422, detail={"code": "EMPTY_IMAGE", "message": "Multipart field 'file' is required"})
        image_bytes = await upload.read()
        if len(image_bytes) > settings.MAX_IMAGE_BYTES:
            raise HTTPException(status_code=413, detail={"code": "IMAGE_TOO_LARGE"})
        declared = (getattr(upload, "content_type", "") or "").split(";")[0].strip().lower()
        if form.get("mode"):
            req_mode = str(form.get("mode")).strip()
        if form.get("model_id"):
            req_model_id = str(form.get("model_id")).strip()
        if form.get("selected_crop"):
            req_crop = str(form.get("selected_crop")).strip()
    else:
        chunks = []
        size = 0
        async for chunk in request.stream():
            size += len(chunk)
            if size > settings.MAX_IMAGE_BYTES:
                raise HTTPException(status_code=413, detail={"code": "IMAGE_TOO_LARGE"})
            chunks.append(chunk)
        image_bytes = b"".join(chunks)
        declared = content_type

    req_mode = req_mode.upper()
    if req_mode not in ("AUTO_DUAL", "MANUAL"):
        raise HTTPException(status_code=422, detail={"code": "INVALID_MODE", "message": "mode must be AUTO_DUAL or MANUAL"})

    try:
        actual_type = _sniff_format(image_bytes)
    except ImageValidationError as exc:
        raise HTTPException(status_code=422, detail={"code": exc.code, "message": str(exc)}) from exc

    if declared not in ("", "application/octet-stream", actual_type):
        raise HTTPException(status_code=422, detail={"code": "CONTENT_TYPE_MISMATCH"})

    registry = get_hybrid_registry()
    if req_mode == "MANUAL" and (not req_model_id or not registry.has_model(req_model_id)):
        raise HTTPException(
            status_code=422,
            detail={"code": "INVALID_MODEL_ID", "message": "Valid model_id is required for MANUAL mode"},
        )

    return await anyio.to_thread.run_sync(
        registry.predict_hybrid,
        image_bytes,
        actual_type,
        req_mode,  # type: ignore[arg-type]
        req_model_id,
        req_crop,
    )
