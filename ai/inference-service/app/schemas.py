"""Request and response models for the inference API."""

from __future__ import annotations

from typing import List, Literal, Optional

from pydantic import BaseModel, Field

MaterialCode = Literal["PCB", "CABLE", "BATTERY", "MOTOR", "ALUMINIUM", "PLASTIC"]

PredictionStatus = Literal[
    "OK",                 # a supported class above the confidence threshold
    "UNCERTAIN",          # below the threshold; no label is returned
    "UNSUPPORTED_CATEGORY"  # best class is not in the supported list
]


class Candidate(BaseModel):
    materialCode: str
    confidence: float = Field(ge=0.0, le=1.0)


class PredictionResponse(BaseModel):
    status: PredictionStatus
    materialCode: Optional[MaterialCode] = None
    confidence: Optional[float] = Field(default=None, ge=0.0, le=1.0)
    candidateCode: Optional[str] = None
    candidateConfidence: Optional[float] = Field(default=None, ge=0.0, le=1.0)
    candidates: List[Candidate] = Field(default_factory=list)
    modelName: str
    modelVersion: str
    inferenceId: str
    processedAt: str
    message: Optional[str] = None
    # Why a label was withheld, e.g. "no_similar_training_example".
    rejectionReason: Optional[str] = None


class HealthResponse(BaseModel):
    status: Literal["ok", "degraded"]
    modelLoaded: bool
    modelName: str
    modelVersion: str
    supportedClasses: List[str]
    reason: Optional[str] = None


class VersionResponse(BaseModel):
    service: str
    modelLoaded: bool
    modelName: str
    modelVersion: str
    labels: List[str]
    supportedClasses: List[str]
    unsupportedClasses: List[str]
    inputSize: Optional[int] = None
    rejectionMethod: Optional[str] = None
    rejectionThreshold: Optional[float] = None
    metadata: Optional[dict] = None


class ErrorResponse(BaseModel):
    code: str
    message: str
    inferenceId: Optional[str] = None
