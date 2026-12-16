"""CircularChain material inference service.

Endpoints:
  GET  /health
  GET  /version
  POST /v1/predict   multipart field "file"
"""

from __future__ import annotations

import time
from datetime import datetime, timezone
from typing import Optional

from fastapi import FastAPI, File, Request, UploadFile
from fastapi.responses import JSONResponse

from .config import Settings
from .model import MaterialPredictor, ModelNotLoaded
from .schemas import (ErrorResponse, HealthResponse, PredictionResponse,
                      VersionResponse)
from .validation import InvalidImage, load_image, new_inference_id


def create_app(settings: Optional[Settings] = None,
               predictor: Optional[MaterialPredictor] = None) -> FastAPI:
    settings = settings or Settings.from_env()
    predictor = predictor or MaterialPredictor(settings)
    app = FastAPI(
        title="CircularChain material inference",
        version="1.0.0",
        docs_url=None,
        redoc_url=None,
    )
    app.state.settings = settings
    app.state.predictor = predictor

    def error(status: int, code: str, message: str,
              inference_id: str | None = None) -> JSONResponse:
        body = ErrorResponse(code=code, message=message,
                             inferenceId=inference_id).model_dump()
        return JSONResponse(status_code=status, content=body)

    @app.get("/health", response_model=HealthResponse)
    def health():
        state = predictor.state()
        return HealthResponse(
            status="ok" if state.loaded else "degraded",
            modelLoaded=state.loaded,
            modelName=state.model_name,
            modelVersion=state.model_version,
            supportedClasses=state.supported,
            reason=None if state.loaded else state.reason,
        )

    @app.get("/version", response_model=VersionResponse)
    def version():
        state = predictor.state()
        return VersionResponse(
            service=settings.service_name,
            modelLoaded=state.loaded,
            modelName=state.model_name,
            modelVersion=state.model_version,
            labels=state.labels,
            supportedClasses=state.supported,
            unsupportedClasses=state.unsupported or [code for code in state.labels
                                                     if code not in state.supported],
            inputSize=state.input_size,
            rejectionMethod=state.rejection_method,
            rejectionThreshold=state.rejection_threshold,
            metadata=state.metadata or None,
        )

    @app.post("/v1/predict", response_model=PredictionResponse)
    def predict(request: Request, file: UploadFile = File(...)):
        inference_id = new_inference_id()
        state = predictor.state()
        if not state.loaded:
            return error(503, "MODEL_NOT_LOADED",
                         "The model is not loaded. Predictions are unavailable.",
                         inference_id)

        started = time.perf_counter()
        try:
            data = file.file.read(settings.max_upload_bytes + 1)
        except Exception:
            return error(400, "INVALID_IMAGE", "The image could not be read.",
                         inference_id)
        if len(data) > settings.max_upload_bytes:
            return error(413, "FILE_TOO_LARGE", "The image is too large.",
                         inference_id)

        try:
            image = load_image(data, settings.max_upload_bytes, settings.max_pixels)
        except InvalidImage as exc:
            return error(422, "INVALID_IMAGE", str(exc), inference_id)

        try:
            raw = predictor.predict(image)
        except ModelNotLoaded as exc:
            return error(503, "MODEL_NOT_LOADED",
                         f"The model is not available: {exc}", inference_id)

        processed_at = datetime.now(timezone.utc).isoformat()
        candidate = raw.candidate_code
        confidence = raw.candidate_confidence

        if candidate is None or confidence is None:
            return PredictionResponse(
                status="UNCERTAIN", materialCode=None, confidence=None,
                modelName=state.model_name, modelVersion=state.model_version,
                inferenceId=inference_id, processedAt=processed_at,
                candidates=raw.candidates,
                message="No usable class was produced.",
            )

        if candidate not in state.supported:
            return PredictionResponse(
                status="UNSUPPORTED_CATEGORY", materialCode=None, confidence=None,
                candidateCode=candidate, candidateConfidence=confidence,
                candidates=raw.candidates, modelName=state.model_name,
                modelVersion=state.model_version, inferenceId=inference_id,
                processedAt=processed_at,
                rejectionReason="unsupported_category",
                message=(f"The best class {candidate} is not supported by this "
                         "model. A human must choose the material."),
            )

        if raw.rejected:
            return PredictionResponse(
                status="UNSUPPORTED_CATEGORY", materialCode=None, confidence=None,
                candidateCode=candidate, candidateConfidence=confidence,
                candidates=raw.candidates, modelName=state.model_name,
                modelVersion=state.model_version, inferenceId=inference_id,
                processedAt=processed_at,
                rejectionReason=raw.rejection_reason or "unknown_material",
                message=("The photo does not look like any material this model "
                         "was trained on. A human must choose the material."),
            )

        if confidence < settings.confidence_threshold:
            return PredictionResponse(
                status="UNCERTAIN", materialCode=None, confidence=None,
                candidateCode=candidate, candidateConfidence=confidence,
                candidates=raw.candidates, modelName=state.model_name,
                modelVersion=state.model_version, inferenceId=inference_id,
                processedAt=processed_at,
                rejectionReason="low_confidence",
                message=(f"The best class {candidate} scored "
                         f"{confidence:.2f}, below the {settings.confidence_threshold:.2f} "
                         "threshold. A human must choose the material."),
            )

        return PredictionResponse(
            status="OK",
            materialCode=candidate,
            confidence=confidence,
            candidateCode=candidate,
            candidateConfidence=confidence,
            candidates=raw.candidates,
            modelName=state.model_name,
            modelVersion=state.model_version,
            inferenceId=inference_id,
            processedAt=processed_at,
            message=f"Prediction completed in "
                    f"{(time.perf_counter() - started) * 1000:.0f} ms.",
        )

    return app


app = create_app()
