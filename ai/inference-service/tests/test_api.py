"""Tests for image validation and the prediction endpoint.

Run: pytest -q
The tests use a fake predictor, so they run without a trained model or PyTorch.
"""

from __future__ import annotations

import io
from pathlib import Path

import pytest
from fastapi.testclient import TestClient
from PIL import Image

from app.config import Settings
from app.main import create_app
from app.model import ModelState, RawPrediction
from app.schemas import Candidate
from app.validation import InvalidImage, detect_magic, load_image


class FakePredictor:
    def __init__(self, loaded=True, code="PCB", confidence=0.9, supported=None,
                 rejected=False, rejection_reason=None):
        self.loaded = loaded
        self.code = code
        self.confidence = confidence
        self.supported = supported or ["PCB", "CABLE", "BATTERY",
                                       "MOTOR", "ALUMINIUM", "PLASTIC"]
        self.rejected = rejected
        self.rejection_reason = rejection_reason

    def state(self) -> ModelState:
        return ModelState(
            loaded=self.loaded,
            reason=None if self.loaded else "weights_missing: test",
            model_name="fake-mobilenet",
            model_version="test-v1",
            labels=self.supported,
            supported=self.supported,
        )

    def predict(self, image):
        return RawPrediction(
            candidate_code=self.code,
            candidate_confidence=self.confidence,
            candidates=[Candidate(materialCode=self.code,
                                  confidence=self.confidence)],
            rejected=self.rejected,
            rejection_reason=self.rejection_reason,
        )


def png_bytes(size=(224, 224), color=(120, 80, 40)) -> bytes:
    buffer = io.BytesIO()
    Image.new("RGB", size, color).save(buffer, format="PNG")
    return buffer.getvalue()


@pytest.fixture()
def settings(tmp_path: Path) -> Settings:
    return Settings(
        model_path=tmp_path / "model.pt",
        metadata_path=tmp_path / "metadata.json",
        max_upload_bytes=5 * 1024 * 1024,
        max_pixels=40_000_000,
        confidence_threshold=0.55,
        low_confidence_threshold=0.35,
        service_name="test-service",
    )


def client(settings, predictor) -> TestClient:
    return TestClient(create_app(settings=settings, predictor=predictor))


def test_magic_bytes():
    assert detect_magic(png_bytes()) == "PNG"
    assert detect_magic(b"\xff\xd8\xff\xe0" + b"0" * 20) == "JPEG"
    assert detect_magic(b"hello world") is None


def test_rejects_non_image():
    with pytest.raises(InvalidImage):
        load_image(b"not an image", 1000, 1000)


def test_rejects_large_image():
    data = png_bytes(size=(4000, 4000))
    with pytest.raises(InvalidImage):
        load_image(data, 10_000_000, 1_000_000)


def test_health_reports_model_state(settings):
    response = client(settings, FakePredictor()).get("/health")
    assert response.status_code == 200
    assert response.json()["modelLoaded"] is True
    assert response.json()["status"] == "ok"


def test_predict_returns_label(settings):
    response = client(settings, FakePredictor()).post(
        "/v1/predict", files={"file": ("x.png", png_bytes(), "image/png")})
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "OK"
    assert body["materialCode"] == "PCB"
    assert body["confidence"] == 0.9
    assert body["inferenceId"]


def test_invalid_image_returns_422(settings):
    response = client(settings, FakePredictor()).post(
        "/v1/predict", files={"file": ("x.png", b"not an image", "image/png")})
    assert response.status_code == 422
    assert response.json()["code"] == "INVALID_IMAGE"


def test_model_not_loaded_returns_503(settings):
    response = client(settings, FakePredictor(loaded=False)).post(
        "/v1/predict", files={"file": ("x.png", png_bytes(), "image/png")})
    assert response.status_code == 503
    assert response.json()["code"] == "MODEL_NOT_LOADED"


def test_low_confidence_is_uncertain(settings):
    response = client(settings, FakePredictor(confidence=0.4)).post(
        "/v1/predict", files={"file": ("x.png", png_bytes(), "image/png")})
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UNCERTAIN"
    assert body["materialCode"] is None


def test_unsupported_class_is_explicit(settings):
    predictor = FakePredictor(code="PCB", supported=["PLASTIC"])
    response = client(settings, predictor).post(
        "/v1/predict", files={"file": ("x.png", png_bytes(), "image/png")})
    body = response.json()
    assert body["status"] == "UNSUPPORTED_CATEGORY"
    assert body["materialCode"] is None
    assert body["candidateCode"] == "PCB"


def test_unknown_material_is_not_labelled(settings):
    predictor = FakePredictor(code="PCB", confidence=0.99, rejected=True,
                              rejection_reason="no_similar_training_example")
    body = client(settings, predictor).post(
        "/v1/predict", files={"file": ("x.png", png_bytes(), "image/png")}).json()
    assert body["status"] == "UNSUPPORTED_CATEGORY"
    assert body["materialCode"] is None
    assert body["confidence"] is None
    assert body["rejectionReason"] == "no_similar_training_example"


def test_low_confidence_records_reason(settings):
    body = client(settings, FakePredictor(confidence=0.4)).post(
        "/v1/predict", files={"file": ("x.png", png_bytes(), "image/png")}).json()
    assert body["status"] == "UNCERTAIN"
    assert body["rejectionReason"] == "low_confidence"


def test_empty_upload_is_rejected(settings):
    response = client(settings, FakePredictor()).post(
        "/v1/predict", files={"file": ("x.png", b"", "image/png")})
    assert response.status_code == 422
