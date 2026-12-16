"""Evaluate a trained CircularChain material model on the test split.

Writes evaluation.json and evaluation.md with accuracy, macro and weighted
precision/recall/F1, per-class metrics, support, a confusion matrix and a
majority-class baseline. These numbers are measured; nothing is estimated.

The test split is loaded once, after training and model selection are finished.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
import torch
import torchvision
from sklearn.metrics import (accuracy_score, classification_report,
                             confusion_matrix, precision_recall_fscore_support)
from torch.utils.data import DataLoader

from train import SplitDataset, build_transforms, macro_f1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--run", required=True, type=Path,
                        help="folder with model.pt and metadata.json")
    parser.add_argument("--data", required=True, type=Path,
                        help="prepared dataset root (uses the test split)")
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--batch-size", type=int, default=32)
    parser.add_argument("--workers", type=int, default=0)
    args = parser.parse_args()

    metadata = json.loads((args.run / "metadata.json").read_text(encoding="utf-8"))
    labels = [str(label).upper() for label in metadata["labels"]]
    _, eval_tf = build_transforms()
    test_ds = SplitDataset(args.data, "test", eval_tf, classes=labels)
    loader = DataLoader(test_ds, batch_size=args.batch_size, shuffle=False,
                        num_workers=args.workers)

    model = torchvision.models.mobilenet_v3_small(weights=None)
    model.classifier[-1] = torch.nn.Linear(
        model.classifier[-1].in_features, len(labels))
    state = torch.load(args.run / "model.pt", map_location="cpu", weights_only=True)
    model.load_state_dict(state)
    model.eval()

    y_true, y_pred = [], []
    losses = []
    criterion = torch.nn.CrossEntropyLoss()
    with torch.no_grad():
        for images, targets in loader:
            outputs = model(images)
            losses.append(criterion(outputs, targets).item() * images.size(0))
            y_pred.extend(outputs.argmax(1).tolist())
            y_true.extend(targets.tolist())

    names = list(test_ds.classes)
    accuracy = accuracy_score(y_true, y_pred)
    precision, recall, f1, support = precision_recall_fscore_support(
        y_true, y_pred, labels=range(len(names)), zero_division=0)
    macro = precision_recall_fscore_support(
        y_true, y_pred, average="macro", zero_division=0)
    weighted = precision_recall_fscore_support(
        y_true, y_pred, average="weighted", zero_division=0)
    matrix = confusion_matrix(y_true, y_pred, labels=range(len(names))).tolist()

    majority_index = int(np.argmax(np.bincount(y_true, minlength=len(names))))
    majority_pred = [majority_index] * len(y_true)
    baseline = {
        "class": names[majority_index],
        "accuracy": round(float(accuracy_score(y_true, majority_pred)), 4),
        "macroF1": round(float(macro_f1(y_true, majority_pred, len(names))), 4),
        "note": "Always predicts the majority class in the test split.",
    }

    history = metadata.get("history", [])
    final = history[-1] if history else {}

    result = {
        "modelVersion": metadata.get("modelVersion"),
        "modelName": metadata.get("modelName"),
        "datasetHash": metadata.get("dataset", {}).get("hash"),
        "testImages": len(y_true),
        "classes": names,
        "accuracy": round(float(accuracy), 4),
        "macro": {"precision": round(float(macro[0]), 4),
                  "recall": round(float(macro[1]), 4),
                  "f1": round(float(macro[2]), 4)},
        "weighted": {"precision": round(float(weighted[0]), 4),
                     "recall": round(float(weighted[1]), 4),
                     "f1": round(float(weighted[2]), 4)},
        "perClass": [
            {"class": names[i], "precision": round(float(precision[i]), 4),
             "recall": round(float(recall[i]), 4), "f1": round(float(f1[i]), 4),
             "support": int(support[i])}
            for i in range(len(names))
        ],
        "confusionMatrix": {
            "labels": names,
            "rows": "actual",
            "columns": "predicted",
            "values": matrix,
        },
        "testLoss": round(float(sum(losses) / max(len(y_true), 1)), 4),
        "training": {
            "bestEpoch": metadata.get("bestEpoch"),
            "bestValidationMacroF1": metadata.get("bestValidationMacroF1"),
            "finalTrainLoss": final.get("trainLoss"),
            "finalValLoss": final.get("valLoss"),
            "finalTrainAccuracy": final.get("trainAcc"),
            "finalValAccuracy": final.get("valAcc"),
            "epochsRun": len(history),
            "history": history,
        },
        "baseline": baseline,
        "beatsBaselineAccuracy": bool(accuracy > baseline["accuracy"]),
        "beatsBaselineMacroF1": bool(float(macro[2]) > baseline["macroF1"]),
        "classificationReport": classification_report(
            y_true, y_pred, target_names=names, zero_division=0),
        "notes": [
            "Test split was not used for training or model selection.",
            "Softmax scores are not calibrated probabilities.",
        ],
    }

    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / "evaluation.json").write_text(json.dumps(result, indent=2),
                                               encoding="utf-8")

    lines = [
        f"# Evaluation - {result['modelVersion']}",
        "",
        f"Test images: {result['testImages']}",
        f"Accuracy: {result['accuracy']}",
        "",
        f"Macro precision/recall/F1: {macro[0]:.4f} / {macro[1]:.4f} / {macro[2]:.4f}",
        f"Weighted precision/recall/F1: {weighted[0]:.4f} / {weighted[1]:.4f} / {weighted[2]:.4f}",
        "",
        f"Majority baseline ({baseline['class']}): accuracy {baseline['accuracy']}, "
        f"macro F1 {baseline['macroF1']}",
        f"Test cross-entropy loss: {result['testLoss']}",
        "",
        "## Per class",
        "",
        "| Class | Precision | Recall | F1 | Support |",
        "| --- | --- | --- | --- | --- |",
    ]
    for row in result["perClass"]:
        lines.append(f"| {row['class']} | {row['precision']} | {row['recall']} | "
                     f"{row['f1']} | {row['support']} |")
    lines += ["", "## Confusion matrix (rows actual, columns predicted)", "",
              "| | " + " | ".join(names) + " |",
              "| --- | " + " | ".join("---" for _ in names) + " |"]
    for name, row in zip(names, matrix):
        lines.append(f"| {name} | " + " | ".join(str(value) for value in row) + " |")
    lines += ["", "## Sklearn report", "", "```",
              result["classificationReport"].rstrip(), "```", ""]
    (args.out / "evaluation.md").write_text("\n".join(lines), encoding="utf-8")

    print(json.dumps({key: result[key] for key in
                      ("testImages", "accuracy", "macro", "weighted",
                       "baseline", "beatsBaselineAccuracy", "beatsBaselineMacroF1")},
                     indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
