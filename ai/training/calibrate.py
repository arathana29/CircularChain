"""Fit and report temperature scaling for etid-v1.

The temperature is fitted on the validation split only. Metrics are then
reported for validation and for the test split without changing the fitted
value. Raw softmax is never called calibrated confidence.

Run (after rejection_experiment.py wrote the feature cache):
    python calibrate.py --cache <reports>/rejection_features.npz \
        --out <reports>/calibration.json
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np


def softmax(logits: np.ndarray) -> np.ndarray:
    shifted = logits - logits.max(axis=1, keepdims=True)
    exp = np.exp(shifted)
    return exp / exp.sum(axis=1, keepdims=True)


def nll(probability: np.ndarray, labels: np.ndarray) -> float:
    chosen = probability[np.arange(len(labels)), labels]
    return float(-np.log(np.clip(chosen, 1e-12, 1.0)).mean())


def ece(probability: np.ndarray, labels: np.ndarray, bins: int = 15) -> float:
    confidence = probability.max(axis=1)
    correct = (probability.argmax(axis=1) == labels).astype(float)
    edges = np.linspace(0.0, 1.0, bins + 1)
    total = 0.0
    for low, high in zip(edges[:-1], edges[1:]):
        mask = (confidence > low) & (confidence <= high)
        if not mask.any():
            continue
        total += mask.mean() * abs(confidence[mask].mean() - correct[mask].mean())
    return float(total)


def brier(probability: np.ndarray, labels: np.ndarray) -> float:
    onehot = np.zeros_like(probability)
    onehot[np.arange(len(labels)), labels] = 1.0
    return float(((probability - onehot) ** 2).sum(axis=1).mean())


def fit_temperature(logits: np.ndarray, labels: np.ndarray) -> float:
    best_temperature, best_nll = 1.0, float("inf")
    for temperature in np.concatenate([np.linspace(0.25, 3.0, 56),
                                       np.linspace(3.1, 10.0, 20)]):
        value = nll(softmax(logits / temperature), labels)
        if value < best_nll:
            best_temperature, best_nll = float(temperature), value
    return round(best_temperature, 4)


def report(logits, labels, temperature) -> dict:
    raw = softmax(logits)
    calibrated = softmax(logits / temperature)
    return {
        "accuracy": round(float((raw.argmax(axis=1) == labels).mean()), 4),
        "raw": {
            "nll": round(nll(raw, labels), 4),
            "ece15": round(ece(raw, labels), 4),
            "brier": round(brier(raw, labels), 4),
            "meanTopConfidence": round(float(raw.max(axis=1).mean()), 4),
        },
        "temperatureScaled": {
            "nll": round(nll(calibrated, labels), 4),
            "ece15": round(ece(calibrated, labels), 4),
            "brier": round(brier(calibrated, labels), 4),
            "meanTopConfidence": round(float(calibrated.max(axis=1).mean()), 4),
        },
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()

    data = np.load(args.cache)
    classes = [str(value) for value in data["classes"]]
    to_index = {code: index for index, code in enumerate(classes)}

    def labels_of(split: str) -> np.ndarray:
        return np.array([to_index[str(code)] for code in data[f"{split}_labels"]])

    val_logits = data["val_logits"]
    val_labels = labels_of("val")
    test_logits = data["test_logits"]
    test_labels = labels_of("test")

    temperature = fit_temperature(val_logits, val_labels)
    result = {
        "modelVersion": "etid-v1",
        "created": "2026-12-11",
        "method": "single-parameter temperature scaling",
        "fittedOn": "prepared validation split only",
        "temperature": temperature,
        "validation": report(val_logits, val_labels, temperature),
        "test": report(test_logits, test_labels, temperature),
        "notes": [
            "Temperature is fitted on validation data and applied unchanged to test.",
            "The test split was not used to choose the temperature.",
            "Raw softmax values are not calibrated confidence.",
            "Metrics after rejection use only accepted images; see rejection_evaluation.json.",
        ],
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
