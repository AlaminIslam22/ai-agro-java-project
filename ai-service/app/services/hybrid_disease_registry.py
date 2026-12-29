from concurrent.futures import ThreadPoolExecutor

from app.schemas.hybrid_inference import (
    HybridInferenceResponse,
    HybridStatus,
    ModelPredictionResult,
    ModelRegistryResponse,
    PredictionComparison,
    PredictionMode,
)
from app.services.disease_adapters import DiseaseModelAdapter, canonicalize_crop


def compare_predictions(results: dict[str, ModelPredictionResult]) -> PredictionComparison:
    """
    Explicit, conservative cross-model comparison.
    - Always keeps winner=None because raw softmax confidences are not calibrated across models.
    - Never infers agreement/disagreement from incompatible raw label strings.
    """
    usable = [r for r in results.values() if r.status == "AVAILABLE" and r.crop and r.normalized_condition]
    if len(usable) < 2:
        return PredictionComparison(
            comparable=False,
            crop_agreement="NOT_COMPARABLE",
            condition_agreement="NOT_COMPARABLE",
            winner=None,
            explanation=(
                "Comparison requires valid predictions from two models. Raw confidence scores are not directly comparable."
            ),
        )

    a, b = usable[0], usable[1]
    crop_match = a.crop == b.crop
    cond_match = crop_match and (a.normalized_condition == b.normalized_condition)

    if cond_match:
        return PredictionComparison(
            comparable=True,
            crop_agreement="AGREE",
            condition_agreement="AGREE",
            winner=None,
            explanation=(
                f"Both models agree on crop '{a.crop}' and normalized condition '{a.normalized_condition}'. "
                "This is model agreement only, not a confirmed agronomic diagnosis. "
                "No automatic winner is selected because raw confidence scores are not calibrated across models."
            ),
        )
    if crop_match:
        return PredictionComparison(
            comparable=True,
            crop_agreement="AGREE",
            condition_agreement="DISAGREE",
            winner=None,
            explanation=(
                f"Both models agree on crop '{a.crop}', but disagree on condition "
                f"('{a.condition}' vs '{b.condition}'). "
                "No automatic winner is selected because raw confidence scores are not calibrated across models."
            ),
        )
    return PredictionComparison(
        comparable=True,
        crop_agreement="DISAGREE",
        condition_agreement="DISAGREE",
        winner=None,
        explanation=(
            f"Models disagree on crop ('{a.crop}' vs '{b.crop}'). "
            "Verify the uploaded leaf photo and consult an agronomist. "
            "No automatic winner is selected because raw confidence scores are not calibrated across models."
        ),
    )


class HybridModelRegistry:
    """Extensible registry managing independent crop-disease model adapters."""

    def __init__(self, adapters: list[DiseaseModelAdapter]):
        self._adapters: dict[str, DiseaseModelAdapter] = {a.model_id: a for a in adapters}
        self._executor = ThreadPoolExecutor(max_workers=max(2, len(adapters)), thread_name_prefix="agroai-model")

    def list_models(self) -> ModelRegistryResponse:
        infos = [a.info() for a in self._adapters.values()]
        return ModelRegistryResponse(
            models=infos,
            default_mode="AUTO_DUAL",
            available_count=sum(1 for i in infos if i.available),
            total_count=len(infos),
        )

    def has_model(self, model_id: str) -> bool:
        return model_id in self._adapters

    def predict_hybrid(
        self,
        image_bytes: bytes,
        declared_content_type: str = "",
        mode: PredictionMode = "AUTO_DUAL",
        model_id: str | None = None,
        selected_crop: str | None = None,
    ) -> HybridInferenceResponse:
        canon_crop = canonicalize_crop(selected_crop)

        if mode == "MANUAL":
            if not model_id or model_id not in self._adapters:
                raise ValueError(f"Unknown model_id '{model_id}'. Available: {', '.join(self._adapters.keys())}")
            adapter = self._adapters[model_id]
            res = adapter.predict(image_bytes, declared_content_type, selected_crop=canon_crop)
            results = {model_id: res}
            status: HybridStatus = "SUCCESS" if res.status == "AVAILABLE" else "FAILED"
            return HybridInferenceResponse(
                status=status,
                mode="MANUAL",
                requested_model_id=model_id,
                selected_crop=canon_crop,
                partial=False,
                models=results,
                comparison=PredictionComparison(
                    comparable=False,
                    crop_agreement="NOT_COMPARABLE",
                    condition_agreement="NOT_COMPARABLE",
                    winner=None,
                    explanation="Manual single-model mode was requested; only the selected model ran.",
                ),
                winner=None,
                warnings=list(res.warnings),
                message=(
                    f"{adapter.display_name} prediction completed."
                    if status == "SUCCESS"
                    else (res.error_message or f"{adapter.display_name} could not produce a prediction.")
                ),
            )

        # AUTO_DUAL: run all registered adapters in parallel (each adapter guards its own TFLite lock)
        futures = {
            mid: self._executor.submit(adapter.predict, image_bytes, declared_content_type, canon_crop)
            for mid, adapter in self._adapters.items()
        }
        results = {mid: fut.result() for mid, fut in futures.items()}
        ok_count = sum(1 for r in results.values() if r.status == "AVAILABLE")
        total = len(results)

        if ok_count == total and total > 0:
            status = "SUCCESS"
            partial = False
            message = "Dual-model prediction completed."
        elif ok_count > 0:
            status = "PARTIAL"
            partial = True
            message = "Partial result: only one model returned a valid prediction."
        else:
            status = "FAILED"
            partial = False
            message = "Neither model could return a valid prediction."

        comparison = compare_predictions(results)
        agg_warnings: list[str] = []
        for mid, res in results.items():
            if res.status != "AVAILABLE":
                agg_warnings.append(f"{res.display_name} status: {res.status} ({res.error_message or 'unavailable'}).")
            for w in res.warnings:
                agg_warnings.append(f"[{res.display_name}] {w}")

        return HybridInferenceResponse(
            status=status,
            mode="AUTO_DUAL",
            requested_model_id=None,
            selected_crop=canon_crop,
            partial=partial,
            models=results,
            comparison=comparison,
            winner=None,
            warnings=agg_warnings,
            message=message,
        )
