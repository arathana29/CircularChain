"""Model loading and prediction.

The model is a MobileNetV3-Small trained by ai/training/train.py. This module
returns a clear unavailable state when the weights, PyTorch or the metadata are
missing. It never produces a random or default label.

Unknown-material rejection uses a k-nearest-neighbour rule in the penultimate
embedding space. It was selected and measured by ai/training/rejection_experiment.py.
The reference matrix is built from the training split only. If the reference
file is missing, the model is reported as not loaded instead of silently
accepting every input.
"""

from __future__ import annotations

import json
import threading
from dataclasses import dataclass, field
from typing import List, Optional

from .config import Settings
from .schemas import Candidate

IMAGENET_MEAN = (0.485, 0.456, 0.406)
IMAGENET_STD = (0.229, 0.224, 0.225)


class ModelNotLoaded(RuntimeError):
    pass


@dataclass
class ModelState:
    loaded: bool = False
    reason: Optional[str] = None
    model_name: str = "not-configured"
    model_version: str = "none"
    labels: List[str] = field(default_factory=list)
    supported: List[str] = field(default_factory=list)
    unsupported: List[str] = field(default_factory=list)
    input_size: int = 224
    metadata: dict = field(default_factory=dict)
    rejection_method: str = "none"
    rejection_threshold: Optional[float] = None


@dataclass
class RawPrediction:
    candidate_code: Optional[str]
    candidate_confidence: Optional[float]
    candidates: List[Candidate]
    rejected: bool = False
    rejection_reason: Optional[str] = None
    rejection_score: Optional[float] = None


class MaterialPredictor:
    """Thread-safe CPU predictor with lazy loading."""

    def __init__(self, settings: Settings):
        self.settings = settings
        self._lock = threading.Lock()
        self._state: Optional[ModelState] = None
        self._model = None
        self._transform = None
        self._torch = None
        self._reference = None

    # ------------------------------------------------------------------
    # state
    # ------------------------------------------------------------------

    def state(self) -> ModelState:
        with self._lock:
            if self._state is None:
                self._load_locked()
            return self._state or ModelState(reason="model_not_loaded")

    def _load_locked(self) -> None:
        state = ModelState()
        try:
            import torch
            import torchvision
            from torchvision import transforms
        except Exception as exc:  # ImportError or binary mismatch
            state.reason = f"runtime_unavailable: {type(exc).__name__}"
            self._state = state
            return

        if not self.settings.model_path.exists():
            state.reason = f"weights_missing: {self.settings.model_path}"
            self._state = state
            return
        if not self.settings.metadata_path.exists():
            state.reason = f"metadata_missing: {self.settings.metadata_path}"
            self._state = state
            return

        try:
            metadata = json.loads(self.settings.metadata_path.read_text(encoding="utf-8"))
            labels = [str(label).upper() for label in metadata["labels"]]
            rejection = metadata.get("rejection") or {}
            method = str(rejection.get("method", "none"))
            threshold = self.settings.rejection_threshold
            if threshold is None:
                threshold = rejection.get("threshold")
            threshold = None if threshold is None else float(threshold)
            reference = None
            if method == "knn_cosine":
                if threshold is None:
                    state.reason = "rejection_threshold_missing"
                    self._state = state
                    return
                reference_path = self.settings.metadata_path.parent / str(
                    rejection.get("referenceFile", "reference_embeddings.npz"))
                if not reference_path.exists():
                    state.reason = f"rejection_reference_missing: {reference_path}"
                    self._state = state
                    return
                import numpy as np
                vectors = np.load(reference_path)["vectors"]
                reference = torch.nn.functional.normalize(
                    torch.as_tensor(vectors, dtype=torch.float32), dim=1)
                if reference.shape[0] < int(rejection.get("k", 5)):
                    state.reason = "rejection_reference_too_small"
                    self._state = state
                    return
            elif method != "none":
                state.reason = f"rejection_method_unknown: {method}"
                self._state = state
                return

            model = torchvision.models.mobilenet_v3_small(weights=None)
            model.classifier[-1] = torch.nn.Linear(
                model.classifier[-1].in_features, len(labels))
            state_dict = torch.load(self.settings.model_path, map_location="cpu",
                                    weights_only=True)
            model.load_state_dict(state_dict)
            model.eval()
            state.loaded = True
            state.model_name = metadata.get("modelName", "mobilenet_v3_small")
            state.model_version = metadata.get("modelVersion", "unknown")
            state.labels = labels
            state.supported = [str(code).upper() for code in
                               metadata.get("supportedClasses", labels)]
            state.unsupported = [str(code).upper() for code in
                                 metadata.get("unsupportedClasses", [])]
            state.input_size = int(metadata.get("inputSize", 224))
            state.metadata = metadata
            state.rejection_method = method
            state.rejection_threshold = threshold
            self._model = model
            self._torch = torch
            self._reference = reference
            self._transform = transforms.Compose([
                transforms.Resize(256),
                transforms.CenterCrop(state.input_size),
                transforms.ToTensor(),
                transforms.Normalize(IMAGENET_MEAN, IMAGENET_STD),
            ])
        except Exception as exc:  # corrupt weights, wrong shape, bad metadata
            state.reason = f"load_failed: {type(exc).__name__}"
            self._model = None
            self._reference = None
        self._state = state

    # ------------------------------------------------------------------
    # inference
    # ------------------------------------------------------------------

    def predict(self, image) -> RawPrediction:
        """image is a PIL RGB image."""
        state = self.state()
        if not state.loaded or self._model is None or self._transform is None:
            raise ModelNotLoaded(state.reason or "model_not_loaded")

        tensor = self._transform(image).unsqueeze(0)
        with self._torch.no_grad():
            maps = self._model.features(tensor)
            feature = self._torch.flatten(self._model.avgpool(maps), 1)
            logits = self._model.classifier(feature)
            probabilities = self._torch.nn.functional.softmax(logits, dim=1)[0]

        values, indices = probabilities.topk(min(3, len(state.labels)))
        candidates = [
            Candidate(materialCode=state.labels[index].upper(),
                      confidence=round(float(value), 4))
            for value, index in zip(values.tolist(), indices.tolist())
        ]
        top = candidates[0] if candidates else None

        rejected, reason, score = False, None, None
        if state.rejection_method == "knn_cosine" and self._reference is not None:
            unit = self._torch.nn.functional.normalize(feature, dim=1)[0]
            similarity = self._reference @ unit
            k = min(5, similarity.shape[0])
            score = float(similarity.topk(k).values.mean())
            threshold = float(state.rejection_threshold or 0.0)
            if score < threshold:
                rejected = True
                reason = "no_similar_training_example"
            else:
                rejected = False
                reason = "similar_to_training_example"

        return RawPrediction(
            candidate_code=top.materialCode if top else None,
            candidate_confidence=top.confidence if top else None,
            candidates=candidates,
            rejected=rejected,
            rejection_reason=reason,
            rejection_score=None if score is None else round(score, 4),
        )
