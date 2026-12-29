from datetime import datetime, timezone
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field

PredictionMode = Literal["AUTO_DUAL", "MANUAL"]
ModelStatus = Literal["AVAILABLE", "UNAVAILABLE", "UNSUPPORTED_CROP", "INFERENCE_ERROR"]
HybridStatus = Literal["SUCCESS", "PARTIAL", "FAILED"]
AgreementStatus = Literal["AGREE", "DISAGREE", "CROP_ONLY_AGREE", "NOT_COMPARABLE"]


class DiseaseModelInfo(BaseModel):
    model_config = ConfigDict(extra="forbid")

    model_id: str
    display_name: str
    model_version: str
    available: bool
    status: Literal["AVAILABLE", "UNAVAILABLE"]
    class_count: int = 0
    supported_crops: list[str] = Field(default_factory=list)
    preprocessing_version: str
    input_shape: list[int] = Field(default_factory=list)
    input_color: str = "RGB"
    confidence_threshold: float
    confidence_threshold_semantics: str
    supports_unknown_rejection: bool = False
    error_code: str | None = None
    error_message: str | None = None


class ModelRegistryResponse(BaseModel):
    model_config = ConfigDict(extra="forbid")

    models: list[DiseaseModelInfo]
    default_mode: PredictionMode = "AUTO_DUAL"
    available_count: int
    total_count: int


class RankedPrediction(BaseModel):
    model_config = ConfigDict(extra="forbid")

    class_index: int = Field(ge=0)
    raw_label: str
    crop: str
    condition: str
    normalized_condition: str
    score: float = Field(ge=0, le=1)
    confidence_percent: float = Field(ge=0, le=100)
    within_crop_score: float | None = Field(default=None, ge=0, le=1)
    within_crop_percent: float | None = Field(default=None, ge=0, le=100)
    is_healthy: bool


class ModelPredictionResult(BaseModel):
    model_config = ConfigDict(extra="forbid")

    model_id: str
    display_name: str
    model_version: str
    status: ModelStatus
    available: bool
    predicted_class: str | None = None
    predicted_class_id: str | None = None
    crop: str | None = None
    condition: str | None = None
    normalized_condition: str | None = None
    confidence_score: float | None = Field(default=None, ge=0, le=1)
    confidence_percent: float | None = Field(default=None, ge=0, le=100)
    confidence_threshold: float
    low_confidence: bool | None = None
    crop_mismatch: bool | None = None
    is_healthy: bool | None = None
    top_predictions: list[RankedPrediction] = Field(default_factory=list)
    selected_crop_predictions: list[RankedPrediction] = Field(default_factory=list)
    preprocessing_version: str | None = None
    confidence_semantics: str | None = None
    warnings: list[str] = Field(default_factory=list)
    limitations: list[str] = Field(default_factory=list)
    error_code: str | None = None
    error_message: str | None = None
    latency_ms: float | None = None


class PredictionComparison(BaseModel):
    model_config = ConfigDict(extra="forbid")

    comparable: bool
    crop_agreement: AgreementStatus
    condition_agreement: AgreementStatus
    winner: None = None
    explanation: str


class HybridInferenceResponse(BaseModel):
    model_config = ConfigDict(extra="forbid")

    status: HybridStatus
    mode: PredictionMode
    requested_model_id: str | None = None
    selected_crop: str | None = None
    partial: bool = False
    models: dict[str, ModelPredictionResult] = Field(default_factory=dict)
    comparison: PredictionComparison
    winner: None = None
    warnings: list[str] = Field(default_factory=list)
    message: str
    processed_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    is_mock: Literal[False] = False
