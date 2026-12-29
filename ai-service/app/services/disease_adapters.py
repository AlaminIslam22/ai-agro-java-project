import json
import math
import re
import threading
import time
from pathlib import Path
from typing import Any, Protocol

import cv2
import numpy as np

from app.core.config import settings
from app.core.image_preprocessing import ImageValidationError, _sniff_format
from app.schemas.hybrid_inference import DiseaseModelInfo, ModelPredictionResult, RankedPrediction
from app.services.disease_detection_service import (
    PREPROCESSING_VERSION as SU01_PREPROCESSING_VERSION,
    TARGET_HEIGHT,
    TARGET_WIDTH,
    DiseaseDetectionService,
    is_healthy_class,
)

# Canonical crop aliases used strictly for explicit filtering & cross-model comparison
_CROP_ALIASES: dict[str, str] = {
    "corn": "Maize",
    "maize": "Maize",
    "rice": "Rice",
    "tomato": "Tomato",
    "jute": "Jute",
    "mango": "Mango",
    "beans": "Beans",
    "bean": "Beans",
    "chilli": "Chilli",
    "chili": "Chilli",
    "eggplant": "Eggplant",
    "brinjal": "Eggplant",
    "papaya": "Papaya",
    "guava": "Guava",
    "jackfruit": "Jackfruit",
    "cabbage": "Cabbage",
    "okra": "Okra",
    "cassava": "Cassava",
    "cauliflower": "Cauliflower",
    "banana": "Banana",
    "potato": "Potato",
    "cotton": "Cotton",
    "sugarcane": "Sugarcane",
    "tea": "Tea",
    "wheat": "Wheat",
}

# Explicit condition synonym normalization (only unambiguous equivalents)
_CONDITION_SYNONYMS: dict[str, str] = {
    "normal": "healthy",
    "fresh": "healthy",
    "healthy_leaf": "healthy",
    "healthy_fruit": "healthy",
    "healthy_potatoes": "healthy",
    "fresh_leaf": "healthy",
    "brownspot": "brown_spot",
    "rice_tungro": "tungro",
    "cescospora_leaf_spot": "cercospora_leaf_spot",
    "tomato_yellow_leaf_curl_virus": "yellow_leaf_curl_virus",
    "cb_cassava_blight": "cassava_blight",
    "cm_cassava_mosaic": "cassava_mosaic",
    "altenaria_spot": "alternaria_spot",
}

_COMMON_LIMITATIONS = [
    "AI-assisted crop leaf disease prediction only; not a guaranteed agronomic diagnosis.",
    "Neither Su 0.1 nor AgroAI V2.6 has reliable unknown/non-leaf rejection; unrelated images may still receive predictions.",
    "Consult a qualified agronomist before applying chemical treatments or major crop interventions.",
]


def canonicalize_crop(raw: str | None) -> str | None:
    if raw is None:
        return None
    cleaned = raw.strip().lower().replace("_", " ").replace("-", " ")
    if not cleaned:
        return None
    if cleaned in _CROP_ALIASES:
        return _CROP_ALIASES[cleaned]
    return raw.strip().title()


def _normalize_condition_token(raw_condition: str) -> str:
    token = raw_condition.strip().lower()
    token = re.sub(r"[.\s-]+", "_", token)
    token = re.sub(r"_+", "_", token).strip("_")
    token = _CONDITION_SYNONYMS.get(token, token)
    if token.endswith("_leaf") and "healthy" in token:
        token = "healthy"
    return token


def parse_su01_label(raw_label: str) -> tuple[str, str, str]:
    """Parse Su 0.1 single-underscore labels like 'Rice_Brownspot' or 'Guava_leaf_Rust'."""
    parts = raw_label.split("_", 1)
    raw_crop = parts[0]
    crop = canonicalize_crop(raw_crop) or raw_crop
    rest = parts[1] if len(parts) > 1 else raw_label
    # Strip leading part-of-plant prefixes (leaf_, fruit_) from condition text
    cleaned_rest = re.sub(r"^(leaf|fruit)_+", "", rest.strip(), flags=re.IGNORECASE)
    condition_display = re.sub(r"[_\s]+", " ", cleaned_rest).strip().rstrip(".")
    normalized = _normalize_condition_token(cleaned_rest)
    return crop, condition_display or raw_label, normalized


def parse_v26_label(raw_label: str) -> tuple[str, str, str]:
    """Parse V2.6 double-underscore labels like 'Rice__Brown_spot' or 'Mango__Bacterial Canker'."""
    if "__" in raw_label:
        raw_crop, rest = raw_label.split("__", 1)
    else:
        raw_crop, rest = raw_label.split("_", 1) if "_" in raw_label else (raw_label, raw_label)
    crop = canonicalize_crop(raw_crop) or raw_crop
    condition_display = re.sub(r"[_\s]+", " ", rest).strip()
    normalized = _normalize_condition_token(rest)
    return crop, condition_display or raw_label, normalized


def preprocess_v26_image(image_bytes: bytes, declared_content_type: str = "") -> np.ndarray:
    """
    V2.6 preprocessing contract (independent from Su 0.1):
    - Magic-byte PNG/JPEG validation
    - Decode via OpenCV (BGR -> RGB)
    - Reject blank/uniform images
    - Direct resize to 224x224 RGB float32 in [0, 255]
    - No external /255 or ImageNet mean/std normalization (embedded inside model)
    """
    if not image_bytes:
        raise ImageValidationError("EMPTY_IMAGE", "Image file is empty")
    if len(image_bytes) > settings.MAX_IMAGE_BYTES:
        raise ImageValidationError("IMAGE_TOO_LARGE", "Image exceeds the configured size limit")

    actual_type = _sniff_format(image_bytes)
    declared = (declared_content_type or "").split(";")[0].strip().lower()
    if declared and declared not in ("application/octet-stream", actual_type):
        raise ImageValidationError("CONTENT_TYPE_MISMATCH", "Declared content type does not match image bytes")

    encoded = np.frombuffer(image_bytes, dtype=np.uint8)
    bgr = cv2.imdecode(encoded, cv2.IMREAD_COLOR)
    if bgr is None or bgr.size == 0:
        raise ImageValidationError("CORRUPTED_IMAGE", "Image bytes could not be decoded")

    orig_h, orig_w = bgr.shape[:2]
    if (
        min(orig_w, orig_h) < settings.MIN_IMAGE_SIDE
        or max(orig_w, orig_h) > settings.MAX_IMAGE_SIDE
        or (orig_w * orig_h) > settings.MAX_IMAGE_PIXELS
    ):
        raise ImageValidationError("INVALID_IMAGE_DIMENSIONS", "Image dimensions are outside configured limits")

    rgb = cv2.cvtColor(bgr, cv2.COLOR_BGR2RGB)
    if float(np.std(rgb)) < 2.0:
        raise ImageValidationError(
            "BLANK_IMAGE",
            "Image appears blank or uniform; upload a clear photo of a crop leaf.",
        )

    interp = cv2.INTER_AREA if (orig_w > TARGET_WIDTH or orig_h > TARGET_HEIGHT) else cv2.INTER_LINEAR
    resized = cv2.resize(rgb, (TARGET_WIDTH, TARGET_HEIGHT), interpolation=interp)
    return np.expand_dims(resized.astype(np.float32), axis=0)


class DiseaseModelAdapter(Protocol):
    model_id: str
    display_name: str

    def info(self) -> DiseaseModelInfo: ...
    def supports_crop(self, crop: str | None) -> bool: ...
    def predict(
        self,
        image_bytes: bytes,
        declared_content_type: str = "",
        selected_crop: str | None = None,
    ) -> ModelPredictionResult: ...


class Su01Adapter:
    """Adapter wrapping the existing Su 0.1 DiseaseDetectionService without changing its contract."""

    model_id = "su_0_1"
    display_name = "Su 0.1"

    def __init__(self, service: DiseaseDetectionService):
        self._service = service
        self._crops = self._extract_crops()

    def _extract_crops(self) -> list[str]:
        crops: set[str] = set()
        for label in self._service.labels.values():
            crop, _, _ = parse_su01_label(label)
            crops.add(crop)
        return sorted(crops)

    def info(self) -> DiseaseModelInfo:
        available = self._service.available
        return DiseaseModelInfo(
            model_id=self.model_id,
            display_name=self.display_name,
            model_version=self._service.model_version,
            available=available,
            status="AVAILABLE" if available else "UNAVAILABLE",
            class_count=len(self._service.labels),
            supported_crops=self._crops,
            preprocessing_version=SU01_PREPROCESSING_VERSION,
            input_shape=list(self._service.input_shape or [1, TARGET_HEIGHT, TARGET_WIDTH, 3]),
            input_color="RGB",
            confidence_threshold=settings.DISEASE_MIN_CONFIDENCE,
            confidence_threshold_semantics="Existing Su 0.1 low-confidence warning threshold (uncalibrated).",
            supports_unknown_rejection=False,
            error_code=self._service.error_code,
            error_message=self._service.error_message,
        )

    def supports_crop(self, crop: str | None) -> bool:
        canon = canonicalize_crop(crop)
        if not canon:
            return True
        return canon in self._crops

    def predict(
        self,
        image_bytes: bytes,
        declared_content_type: str = "",
        selected_crop: str | None = None,
    ) -> ModelPredictionResult:
        t0 = time.perf_counter()
        canon_selected = canonicalize_crop(selected_crop)
        if not self._service.available:
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self._service.model_version,
                status="UNAVAILABLE",
                available=False,
                confidence_threshold=settings.DISEASE_MIN_CONFIDENCE,
                error_code=self._service.error_code or "MODEL_UNAVAILABLE",
                error_message=self._service.error_message or "Su 0.1 model is unavailable.",
                limitations=_COMMON_LIMITATIONS,
            )
        if canon_selected and not self.supports_crop(canon_selected):
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self._service.model_version,
                status="UNSUPPORTED_CROP",
                available=True,
                confidence_threshold=settings.DISEASE_MIN_CONFIDENCE,
                warnings=[f"Crop '{canon_selected}' is not supported by {self.display_name}."],
                error_code="UNSUPPORTED_CROP",
                error_message=f"{self.display_name} does not support crop '{canon_selected}'.",
                limitations=_COMMON_LIMITATIONS,
            )

        try:
            # Delegate to the untouched Su 0.1 service (preserves lock, preprocessing & contract)
            resp = self._service.predict(image_bytes, declared_content_type)
            if resp.status != "COMPLETED" or resp.predicted_class is None or resp.confidence_score is None:
                return ModelPredictionResult(
                    model_id=self.model_id,
                    display_name=self.display_name,
                    model_version=self._service.model_version,
                    status="UNAVAILABLE",
                    available=False,
                    confidence_threshold=settings.DISEASE_MIN_CONFIDENCE,
                    error_code=resp.error_code or "MODEL_UNAVAILABLE",
                    error_message=resp.message,
                    limitations=resp.limitations,
                )

            ranked: list[RankedPrediction] = []
            for tp in resp.topPredictions:
                crop, cond, norm = parse_su01_label(tp.className)
                ranked.append(
                    RankedPrediction(
                        class_index=tp.classIndex,
                        raw_label=tp.className,
                        crop=crop,
                        condition=cond,
                        normalized_condition=norm,
                        score=round(tp.confidence / 100.0, 6),
                        confidence_percent=tp.confidence,
                        is_healthy=is_healthy_class(tp.className),
                    )
                )

            top = ranked[0] if ranked else None
            warnings: list[str] = []
            low_conf = resp.confidence_score < settings.DISEASE_MIN_CONFIDENCE
            if low_conf:
                warnings.append(
                    f"Low model confidence ({resp.confidence:.1f}% < {settings.DISEASE_MIN_CONFIDENCE * 100:.0f}% threshold)."
                )
            crop_mismatch = bool(canon_selected and top and top.crop != canon_selected)
            if crop_mismatch and top:
                warnings.append(
                    f"Predicted crop '{top.crop}' differs from selected crop '{canon_selected}'."
                )

            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=resp.model_version or self._service.model_version,
                status="AVAILABLE",
                available=True,
                predicted_class=resp.predicted_class,
                predicted_class_id=resp.predicted_class_id,
                crop=top.crop if top else None,
                condition=top.condition if top else resp.diseaseName,
                normalized_condition=top.normalized_condition if top else None,
                confidence_score=resp.confidence_score,
                confidence_percent=resp.confidence,
                confidence_threshold=settings.DISEASE_MIN_CONFIDENCE,
                low_confidence=low_conf,
                crop_mismatch=crop_mismatch,
                is_healthy=resp.isHealthy,
                top_predictions=ranked,
                selected_crop_predictions=[],
                preprocessing_version=SU01_PREPROCESSING_VERSION,
                confidence_semantics=resp.confidence_semantics,
                warnings=warnings,
                limitations=list(resp.limitations) + [
                    "Su 0.1 exposes Top-3 predictions directly from the preserved DiseaseDetectionService contract."
                ],
                latency_ms=round((time.perf_counter() - t0) * 1000.0, 2),
            )
        except ImageValidationError as exc:
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self._service.model_version,
                status="INFERENCE_ERROR",
                available=True,
                confidence_threshold=settings.DISEASE_MIN_CONFIDENCE,
                error_code=exc.code,
                error_message=str(exc),
                limitations=_COMMON_LIMITATIONS,
            )
        except Exception:
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self._service.model_version,
                status="INFERENCE_ERROR",
                available=True,
                confidence_threshold=settings.DISEASE_MIN_CONFIDENCE,
                error_code="INFERENCE_FAILED",
                error_message=f"{self.display_name} inference failed.",
                limitations=_COMMON_LIMITATIONS,
            )


class AgroAIV26Adapter:
    """Thread-safe adapter for AgroAI V2.6 (94-class, 16-crop float32 TFLite model)."""

    model_id = "v2_6"
    display_name = "AgroAI V2.6"
    MODEL_FILENAME = "model_float32.tflite"
    CLASS_NAMES_FILENAME = "class_names.json"
    METADATA_FILENAME = "metadata.json"
    PREPROCESSING_VERSION = "v26-rgb-224-f32-0-255-embedded-v1"

    def __init__(self, model_dir: Path | None = None):
        self.model_dir = Path(model_dir or settings.V26_MODEL_DIR).resolve()
        self.model_path = self.model_dir / self.MODEL_FILENAME
        self.class_names_path = self.model_dir / self.CLASS_NAMES_FILENAME
        self.metadata_path = self.model_dir / self.METADATA_FILENAME

        self.available: bool = False
        self.model_version: str = "v2_6_94class_20261221_v2"
        self.error_code: str | None = None
        self.error_message: str | None = None
        self.class_names: list[str] = []
        self.supported_crops: list[str] = []
        self.input_shape: tuple[int, ...] | None = None
        self.output_shape: tuple[int, ...] | None = None

        self._interpreter: Any = None
        self._input_index: int = -1
        self._output_index: int = -1
        self._lock = threading.Lock()
        self._load()

    def _load(self) -> None:
        if not self.model_path.is_file():
            self.error_code = "MODEL_NOT_FOUND"
            self.error_message = "AgroAI V2.6 model_float32.tflite artifact is missing."
            return
        if not self.class_names_path.is_file():
            self.error_code = "CLASS_MAPPING_NOT_FOUND"
            self.error_message = "AgroAI V2.6 class_names.json artifact is missing."
            return

        try:
            raw = json.loads(self.class_names_path.read_text(encoding="utf-8"))
            if isinstance(raw, list):
                names = [str(x).strip() for x in raw]
            elif isinstance(raw, dict):
                keys = sorted((int(k) for k in raw.keys()))
                if keys != list(range(len(raw))):
                    raise ValueError("Class mapping indices must be contiguous 0..N-1")
                names = [str(raw[str(k)]).strip() for k in keys]
            else:
                raise ValueError("class_names.json must be a JSON array or index-keyed object")
            if not names or any(not n for n in names):
                raise ValueError("class_names.json contains empty labels")
        except Exception as exc:
            self.error_code = "CLASS_MAPPING_INVALID"
            self.error_message = f"Failed to load V2.6 class names: {exc}"
            return

        if self.metadata_path.is_file():
            try:
                meta = json.loads(self.metadata_path.read_text(encoding="utf-8"))
                if meta.get("model"):
                    self.model_version = str(meta["model"]).strip()
            except Exception:
                pass

        try:
            import ai_edge_litert.interpreter as tflite
        except ImportError as exc:
            self.error_code = "TFLITE_RUNTIME_UNAVAILABLE"
            self.error_message = f"TFLite runtime is not available: {exc}"
            return

        try:
            interpreter = tflite.Interpreter(
                model_path=str(self.model_path),
                num_threads=max(1, settings.TFLITE_NUM_THREADS),
            )
            interpreter.allocate_tensors()
            in_details = interpreter.get_input_details()
            out_details = interpreter.get_output_details()
            if not in_details or not out_details:
                raise ValueError("Model must expose input and output tensors")

            in_shape = tuple(int(d) for d in in_details[0]["shape"])
            out_shape = tuple(int(d) for d in out_details[0]["shape"])
            if in_shape != (1, TARGET_HEIGHT, TARGET_WIDTH, 3) or in_details[0]["dtype"] != np.float32:
                raise ValueError(f"Unexpected V2.6 input tensor {in_shape} {in_details[0]['dtype']}")
            if out_shape != (1, len(names)) or out_details[0]["dtype"] != np.float32:
                raise ValueError(f"Unexpected V2.6 output tensor {out_shape} for {len(names)} classes")

            self._interpreter = interpreter
            self._input_index = int(in_details[0]["index"])
            self._output_index = int(out_details[0]["index"])
            self.class_names = names
            self.supported_crops = sorted({parse_v26_label(lbl)[0] for lbl in names})
            self.input_shape = in_shape
            self.output_shape = out_shape
            self.available = True
            self.error_code = None
            self.error_message = None
        except Exception as exc:
            self._interpreter = None
            self.available = False
            self.error_code = "MODEL_LOAD_FAILED"
            self.error_message = f"Failed to initialize AgroAI V2.6 model: {exc}"

    def info(self) -> DiseaseModelInfo:
        return DiseaseModelInfo(
            model_id=self.model_id,
            display_name=self.display_name,
            model_version=self.model_version,
            available=self.available,
            status="AVAILABLE" if self.available else "UNAVAILABLE",
            class_count=len(self.class_names),
            supported_crops=self.supported_crops,
            preprocessing_version=self.PREPROCESSING_VERSION,
            input_shape=list(self.input_shape or [1, TARGET_HEIGHT, TARGET_WIDTH, 3]),
            input_color="RGB",
            confidence_threshold=settings.V26_MIN_CONFIDENCE,
            confidence_threshold_semantics="Provisional configurable threshold (not a calibrated probability boundary).",
            supports_unknown_rejection=False,
            error_code=self.error_code,
            error_message=self.error_message,
        )

    def supports_crop(self, crop: str | None) -> bool:
        canon = canonicalize_crop(crop)
        if not canon:
            return True
        return canon in self.supported_crops

    def predict(
        self,
        image_bytes: bytes,
        declared_content_type: str = "",
        selected_crop: str | None = None,
    ) -> ModelPredictionResult:
        t0 = time.perf_counter()
        canon_selected = canonicalize_crop(selected_crop)
        if not self.available or self._interpreter is None:
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self.model_version,
                status="UNAVAILABLE",
                available=False,
                confidence_threshold=settings.V26_MIN_CONFIDENCE,
                error_code=self.error_code or "MODEL_UNAVAILABLE",
                error_message=self.error_message or "AgroAI V2.6 model is unavailable.",
                limitations=_COMMON_LIMITATIONS,
            )

        if canon_selected and not self.supports_crop(canon_selected):
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self.model_version,
                status="UNSUPPORTED_CROP",
                available=True,
                confidence_threshold=settings.V26_MIN_CONFIDENCE,
                warnings=[
                    f"Crop '{canon_selected}' is not supported by {self.display_name}. Supported crops: {', '.join(self.supported_crops)}."
                ],
                error_code="UNSUPPORTED_CROP",
                error_message=f"{self.display_name} does not support crop '{canon_selected}'.",
                limitations=_COMMON_LIMITATIONS,
            )

        try:
            batch_tensor = preprocess_v26_image(image_bytes, declared_content_type)
            with self._lock:
                self._interpreter.set_tensor(self._input_index, batch_tensor)
                self._interpreter.invoke()
                raw_output = self._interpreter.get_tensor(self._output_index).copy()

            output = np.asarray(raw_output, dtype=np.float64)
            if output.ndim == 2 and output.shape[0] == 1:
                output = output[0]
            if output.ndim != 1 or output.size != len(self.class_names) or not np.isfinite(output).all():
                raise ValueError("V2.6 output tensor shape or values do not match class_names.json")
            if (output < -1e-6).any() or (output > 1.0 + 1e-6).any() or not math.isclose(float(output.sum()), 1.0, abs_tol=0.02):
                raise ValueError("V2.6 output must be finite softmax probabilities summing to 1.0")

            scores = np.clip(output, 0.0, 1.0)
            ranked_indices = np.argsort(-scores)

            def build_ranked(idx: int, within_score: float | None = None) -> RankedPrediction:
                label = self.class_names[idx]
                crop, cond, norm = parse_v26_label(label)
                sc = float(scores[idx])
                return RankedPrediction(
                    class_index=idx,
                    raw_label=label,
                    crop=crop,
                    condition=cond,
                    normalized_condition=norm,
                    score=sc,
                    confidence_percent=round(sc * 100.0, 2),
                    within_crop_score=within_score,
                    within_crop_percent=round(within_score * 100.0, 2) if within_score is not None else None,
                    is_healthy=is_healthy_class(label),
                )

            top5 = [build_ranked(int(i)) for i in ranked_indices[:5]]
            top = top5[0]

            selected_crop_top5: list[RankedPrediction] = []
            if canon_selected:
                crop_idxs = [
                    i for i, lbl in enumerate(self.class_names) if parse_v26_label(lbl)[0] == canon_selected
                ]
                crop_sum = float(sum(scores[i] for i in crop_idxs))
                crop_idxs_sorted = sorted(crop_idxs, key=lambda i: float(scores[i]), reverse=True)[:5]
                for i in crop_idxs_sorted:
                    within = float(scores[i]) / crop_sum if crop_sum > 0 else 0.0
                    selected_crop_top5.append(build_ranked(i, within_score=within))

            warnings: list[str] = []
            low_conf = top.score < settings.V26_MIN_CONFIDENCE
            if low_conf:
                warnings.append(
                    f"Low model confidence ({top.confidence_percent:.1f}% < provisional {settings.V26_MIN_CONFIDENCE * 100:.0f}% threshold)."
                )
            crop_mismatch = bool(canon_selected and top.crop != canon_selected)
            if crop_mismatch:
                warnings.append(
                    f"Predicted crop '{top.crop}' differs from selected crop '{canon_selected}'."
                )

            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self.model_version,
                status="AVAILABLE",
                available=True,
                predicted_class=top.raw_label,
                predicted_class_id=str(top.class_index),
                crop=top.crop,
                condition=top.condition,
                normalized_condition=top.normalized_condition,
                confidence_score=top.score,
                confidence_percent=top.confidence_percent,
                confidence_threshold=settings.V26_MIN_CONFIDENCE,
                low_confidence=low_conf,
                crop_mismatch=crop_mismatch,
                is_healthy=top.is_healthy,
                top_predictions=top5,
                selected_crop_predictions=selected_crop_top5,
                preprocessing_version=self.PREPROCESSING_VERSION,
                confidence_semantics="Softmax probability across 94 classes (16 crops); provisional 0.70 threshold, uncalibrated.",
                warnings=warnings,
                limitations=list(_COMMON_LIMITATIONS) + [
                    "Within-crop percentages (when selected_crop is supplied) are renormalized within that crop's classes only.",
                ],
                latency_ms=round((time.perf_counter() - t0) * 1000.0, 2),
            )
        except ImageValidationError as exc:
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self.model_version,
                status="INFERENCE_ERROR",
                available=True,
                confidence_threshold=settings.V26_MIN_CONFIDENCE,
                error_code=exc.code,
                error_message=str(exc),
                limitations=_COMMON_LIMITATIONS,
            )
        except Exception:
            return ModelPredictionResult(
                model_id=self.model_id,
                display_name=self.display_name,
                model_version=self.model_version,
                status="INFERENCE_ERROR",
                available=True,
                confidence_threshold=settings.V26_MIN_CONFIDENCE,
                error_code="INFERENCE_FAILED",
                error_message=f"{self.display_name} inference failed.",
                limitations=_COMMON_LIMITATIONS,
            )
