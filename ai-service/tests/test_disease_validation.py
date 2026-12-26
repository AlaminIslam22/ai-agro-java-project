import cv2
import numpy as np
import pytest

from app.core.image_preprocessing import ImageValidationError
from app.services.disease_detection_service import DiseaseDetectionService, preprocess_leaf_image


def _encode_png(arr: np.ndarray) -> bytes:
    ok, buf = cv2.imencode(".png", arr)
    assert ok
    return buf.tobytes()


def test_blank_white_image_is_rejected():
    blank = np.full((256, 256, 3), 255, dtype=np.uint8)
    raw = _encode_png(blank)
    with pytest.raises(ImageValidationError) as exc:
        preprocess_leaf_image(raw, "image/png")
    assert exc.value.code == "BLANK_IMAGE"


def test_textured_image_passes_blank_check():
    rng = np.random.default_rng(42)
    img = rng.integers(0, 255, size=(256, 256, 3), dtype=np.uint8)
    raw = _encode_png(img)
    tensor, w, h, mime = preprocess_leaf_image(raw, "image/png")
    assert tensor.shape == (1, 224, 224, 3)
    assert (w, h) == (256, 256)
    assert mime == "image/png"


def test_low_confidence_adds_honest_disclaimer(monkeypatch):
    service = DiseaseDetectionService()
    if not service.available:
        pytest.skip("TFLite model unavailable in this environment")

    from app.core import config as cfg_module

    monkeypatch.setattr(cfg_module.settings, "DISEASE_MIN_CONFIDENCE", 0.999999)
    rng = np.random.default_rng(7)
    img = rng.integers(0, 255, size=(256, 256, 3), dtype=np.uint8)
    resp = service.predict(_encode_png(img), "image/png")
    assert resp.status == "COMPLETED"
    assert any("Low model confidence" in note for note in resp.limitations)
