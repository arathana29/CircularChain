"""Runtime configuration for the CircularChain inference service.

All values come from environment variables. Nothing secret is logged.
"""

from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path
from typing import Optional


def _int(name: str, default: int) -> int:
    try:
        return int(os.getenv(name, str(default)))
    except ValueError:
        return default


def _float(name: str, default: float) -> float:
    try:
        return float(os.getenv(name, str(default)))
    except ValueError:
        return default


@dataclass(frozen=True)
class Settings:
    model_path: Path
    metadata_path: Path
    max_upload_bytes: int
    max_pixels: int
    confidence_threshold: float
    low_confidence_threshold: float
    service_name: str
    # Optional override of the threshold recorded in metadata.json.
    rejection_threshold: Optional[float] = None

    @staticmethod
    def from_env() -> "Settings":
        return Settings(
            model_path=Path(os.getenv("MODEL_PATH", "./models/model.pt")),
            metadata_path=Path(os.getenv("MODEL_METADATA_PATH", "./models/metadata.json")),
            max_upload_bytes=_int("MAX_UPLOAD_BYTES", 5 * 1024 * 1024),
            max_pixels=_int("MAX_IMAGE_PIXELS", 40_000_000),
            # Below this top-1 score the result is UNCERTAIN, not a label.
            confidence_threshold=_float("CONFIDENCE_THRESHOLD", 0.55),
            low_confidence_threshold=_float("LOW_CONFIDENCE_THRESHOLD", 0.35),
            service_name="circularchain-inference",
            rejection_threshold=(_float("REJECTION_THRESHOLD", 0.0) or None),
        )
