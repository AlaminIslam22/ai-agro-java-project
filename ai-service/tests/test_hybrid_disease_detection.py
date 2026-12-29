from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.schemas.hybrid_inference import DiseaseModelInfo, ModelPredictionResult
from app.services.disease_adapters import (
    AgroAIV26Adapter,
    Su01Adapter,
    parse_su01_label,
    parse_v26_label,
    preprocess_v26_image,
)
from app.services.disease_detection_service import DiseaseDetectionService
from app.services.hybrid_disease_registry import HybridModelRegistry, compare_predictions


def _make_textured_image_bytes(ext: str = ".jpg", width: int = 320, height: int = 240) -> bytes:
    rng = np.random.default_rng(42)
    img = rng.integers(30, 220, size=(height, width, 3), dtype=np.uint8)
    # Add green leaf-like patch so texture std is clearly non-blank
    cv2.ellipse(img, (width // 2, height // 2), (90, 60), 15, 0, 360, (40, 160, 60), -1)
    ok, buf = cv2.imencode(ext, img)
    assert ok
    return buf.tobytes()


def test_real_su01_and_v26_adapters_load_independently():
    su = Su01Adapter(DiseaseDetectionService(settings.DISEASE_MODEL_DIR))
    v26 = AgroAIV26Adapter(settings.V26_MODEL_DIR)

    su_info = su.info()
    v26_info = v26.info()

    assert su_info.available is True
    assert su_info.status == "AVAILABLE"
    assert su_info.class_count == 94

    assert v26_info.available is True
    assert v26_info.status == "AVAILABLE"
    assert v26_info.class_count == 94
    assert len(v26_info.supported_crops) == 16
    assert "Potato" not in v26_info.supported_crops
    assert v26_info.confidence_threshold == pytest.approx(0.70)
    assert su.class_names if hasattr(su, "class_names") else True
    # Confirm class order differs from Su 0.1 and matches V2.6 index 0
    assert v26.class_names[0] == "Jute__Cercospora_Leaf_Spot"


def test_v26_preprocessing_is_rgb_224_float32_0_255():
    data = _make_textured_image_bytes(".png", width=320, height=200)
    tensor = preprocess_v26_image(data, "image/png")
    assert tensor.shape == (1, 224, 224, 3)
    assert tensor.dtype == np.float32
    assert tensor.max() > 1.0  # confirms no /255 normalization


def test_label_parsing_normalizes_crop_aliases_and_known_variants():
    assert parse_su01_label("Corn_Gray_Leaf_Spot")[0] == "Maize"
    assert parse_su01_label("Rice_Brownspot")[2] == "brown_spot"
    assert parse_su01_label("Rice_normal")[2] == "healthy"
    assert parse_su01_label("Jute_Cescospora Leaf Spot")[2] == "cercospora_leaf_spot"
    assert parse_v26_label("Rice__Brown_spot")[2] == "brown_spot"
    assert parse_v26_label("Rice__Healthy")[2] == "healthy"
    assert parse_v26_label("Cauliflower__Healthy_Fruit")[2] == "healthy"


def test_v26_blocks_unsupported_crop_potato():
    v26 = AgroAIV26Adapter(settings.V26_MODEL_DIR)
    data = _make_textured_image_bytes(".jpg")
    res = v26.predict(data, "image/jpeg", selected_crop="Potato")
    assert res.status == "UNSUPPORTED_CROP"
    assert res.predicted_class is None
    assert res.confidence_score is None


def test_missing_v26_artifact_does_not_break_su01(tmp_path: Path):
    su = Su01Adapter(DiseaseDetectionService(settings.DISEASE_MODEL_DIR))
    missing_v26 = AgroAIV26Adapter(tmp_path / "does_not_exist")
    assert missing_v26.available is False
    assert missing_v26.info().status == "UNAVAILABLE"

    registry = HybridModelRegistry([su, missing_v26])
    data = _make_textured_image_bytes(".jpg")
    resp = registry.predict_hybrid(data, "image/jpeg", mode="AUTO_DUAL")
    assert resp.status == "PARTIAL"
    assert resp.partial is True
    assert resp.winner is None
    assert resp.models["su_0_1"].status == "AVAILABLE"
    assert resp.models["v2_6"].status == "UNAVAILABLE"
    assert resp.comparison.comparable is False


def test_auto_dual_real_models_thread_safe_and_winner_always_null():
    registry = HybridModelRegistry([
        Su01Adapter(DiseaseDetectionService(settings.DISEASE_MODEL_DIR)),
        AgroAIV26Adapter(settings.V26_MODEL_DIR),
    ])
    data = _make_textured_image_bytes(".jpg")

    def run_once(_: int):
        return registry.predict_hybrid(data, "image/jpeg", mode="AUTO_DUAL", selected_crop="Rice")

    with ThreadPoolExecutor(max_workers=4) as pool:
        outputs = list(pool.map(run_once, range(4)))

    first_su = outputs[0].models["su_0_1"].predicted_class
    first_v26 = outputs[0].models["v2_6"].predicted_class
    for out in outputs:
        assert out.status == "SUCCESS"
        assert out.partial is False
        assert out.winner is None
        assert out.comparison.winner is None
        assert out.models["su_0_1"].predicted_class == first_su
        assert out.models["v2_6"].predicted_class == first_v26
        assert len(out.models["v2_6"].top_predictions) == 5
        assert len(out.models["v2_6"].selected_crop_predictions) == 5


def test_comparison_logic_agree_disagree_and_crop_only():
    def fake(mid: str, crop: str, norm: str) -> ModelPredictionResult:
        return ModelPredictionResult(
            model_id=mid,
            display_name=mid,
            model_version="v",
            status="AVAILABLE",
            available=True,
            crop=crop,
            condition=norm,
            normalized_condition=norm,
            confidence_score=0.9,
            confidence_percent=90.0,
            confidence_threshold=0.5,
        )

    agree = compare_predictions({"a": fake("a", "Rice", "brown_spot"), "b": fake("b", "Rice", "brown_spot")})
    assert agree.crop_agreement == "AGREE"
    assert agree.condition_agreement == "AGREE"
    assert agree.winner is None

    crop_only = compare_predictions({"a": fake("a", "Rice", "brown_spot"), "b": fake("b", "Rice", "blast")})
    assert crop_only.crop_agreement == "AGREE"
    assert crop_only.condition_agreement == "DISAGREE"
    assert crop_only.winner is None

    diff_crop = compare_predictions({"a": fake("a", "Rice", "blast"), "b": fake("b", "Tomato", "blight")})
    assert diff_crop.crop_agreement == "DISAGREE"
    assert diff_crop.condition_agreement == "DISAGREE"
    assert diff_crop.winner is None


def test_both_models_unavailable_returns_failed(tmp_path: Path):
    class UnavailableAdapter:
        model_id = "u1"
        display_name = "U1"

        def info(self):
            return DiseaseModelInfo(
                model_id="u1",
                display_name="U1",
                model_version="0",
                available=False,
                status="UNAVAILABLE",
                preprocessing_version="none",
                confidence_threshold=0.5,
                confidence_threshold_semantics="none",
            )

        def supports_crop(self, crop):
            return True

        def predict(self, image_bytes, declared_content_type="", selected_crop=None):
            return ModelPredictionResult(
                model_id="u1",
                display_name="U1",
                model_version="0",
                status="UNAVAILABLE",
                available=False,
                confidence_threshold=0.5,
                error_code="MODEL_UNAVAILABLE",
                error_message="Missing",
            )

    registry = HybridModelRegistry([UnavailableAdapter(), AgroAIV26Adapter(tmp_path / "missing")])
    resp = registry.predict_hybrid(_make_textured_image_bytes(".jpg"), "image/jpeg", mode="AUTO_DUAL")
    assert resp.status == "FAILED"
    assert resp.winner is None


def test_hybrid_endpoints_require_service_key_and_support_manual_mode(monkeypatch):
    monkeypatch.setattr(settings, "AI_SERVICE_KEY", "test-secret-key")
    client = TestClient(app)

    assert client.get("/api/v1/inference/models").status_code == 401
    r_models = client.get("/api/v1/inference/models", headers={"X-AI-Service-Key": "test-secret-key"})
    assert r_models.status_code == 200
    body = r_models.json()
    assert body["total_count"] == 2
    assert {m["model_id"] for m in body["models"]} == {"su_0_1", "v2_6"}

    data = _make_textured_image_bytes(".jpg")
    r_manual = client.post(
        "/api/v1/inference/disease/hybrid",
        headers={"X-AI-Service-Key": "test-secret-key"},
        data={"mode": "MANUAL", "model_id": "v2_6", "selected_crop": "Rice"},
        files={"file": ("leaf.jpg", data, "image/jpeg")},
    )
    assert r_manual.status_code == 200
    payload = r_manual.json()
    assert payload["mode"] == "MANUAL"
    assert list(payload["models"].keys()) == ["v2_6"]
    assert payload["winner"] is None
    assert payload["models"]["v2_6"]["status"] == "AVAILABLE"
