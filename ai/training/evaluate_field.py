"""Evaluate etid-v1 on a consented field-photo manifest.

The manifest is the one produced for field validation (see
ai/docs/FIELD-VALIDATION.md). This script never trains and never writes to the
dataset. It reports:

  * coverage and rejection rate,
  * accuracy on accepted photos, with a Wilson 95% interval,
  * known-class false rejection (supported photos that were rejected),
  * unknown-labelled photos accepted as a supported material,
  * outcome counts: accepted label, uncertain, unsupported,
  * a per-material table and a confusion matrix for accepted photos,
  * per-condition breakdown (lighting, distance, angle, object count, ...).

The threshold and model version are read from the run metadata and the
reference file used by the inference service, and printed in the report, so a
result is always tied to one model version and one threshold.

Run:
    python evaluate_field.py --manifest field/manifest.csv \
        --run <runs>/etid-v1 --service <ai>/inference-service/models \
        --out field/evaluation.json
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import math
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np
import torch
import torchvision
from PIL import Image
from torchvision import transforms

IMAGENET_MEAN = (0.485, 0.456, 0.406)
IMAGENET_STD = (0.229, 0.224, 0.225)
SUPPORTED = {"BATTERY", "CABLE", "PCB"}
OUTCOMES = ("LABEL", "UNCERTAIN", "UNSUPPORTED")


def wilson(correct: int, total: int, z: float = 1.96) -> list[float]:
    if total == 0:
        return [0.0, 0.0]
    p = correct / total
    denominator = 1 + z * z / total
    centre = (p + z * z / (2 * total)) / denominator
    margin = z * math.sqrt(p * (1 - p) / total + z * z / (4 * total * total)) / denominator
    return [round(max(0.0, centre - margin), 4), round(min(1.0, centre + margin), 4)]


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def load(run: Path, service: Path):
    metadata = json.loads((run / "metadata.json").read_text(encoding="utf-8"))
    labels = [str(label).upper() for label in metadata["labels"]]
    model = torchvision.models.mobilenet_v3_small(weights=None)
    model.classifier[-1] = torch.nn.Linear(model.classifier[-1].in_features,
                                           len(labels))
    model.load_state_dict(torch.load(run / "model.pt", map_location="cpu",
                                     weights_only=True))
    model.eval()
    rejection = metadata["rejection"]
    reference_path = service / rejection["referenceFile"]
    reference = np.load(reference_path)["vectors"]
    reference = reference / np.linalg.norm(reference, axis=1, keepdims=True)
    return model, labels, reference, float(rejection["threshold"]), metadata, \
        reference_path


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--run", required=True, type=Path)
    parser.add_argument("--service", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--confidence-threshold", type=float, default=0.55,
                        help="Softmax gate used by the service (UNCERTAIN below it).")
    args = parser.parse_args()

    run, service = args.run.resolve(), args.service.resolve()
    model, labels, reference, threshold, metadata, reference_path = load(run, service)
    size = int(metadata.get("inputSize", 224))
    to_tensor = transforms.Compose([
        transforms.Resize(256), transforms.CenterCrop(size),
        transforms.ToTensor(), transforms.Normalize(IMAGENET_MEAN, IMAGENET_STD)])

    rows = list(csv.DictReader(args.manifest.open(newline="", encoding="utf-8")))
    if not rows:
        raise SystemExit("The manifest is empty. No field result can be reported.")

    details = []
    missed_consent = []
    confusion: dict[str, Counter] = defaultdict(Counter)
    by_material: dict[str, dict] = defaultdict(
        lambda: {"total": 0, "accepted": 0, "correct": 0, "rejected": 0})
    by_condition: dict[str, dict] = defaultdict(
        lambda: {"total": 0, "accepted": 0, "correct": 0})

    with torch.no_grad():
        for row in rows:
            path = Path(row["path"])
            label = (row.get("material_label") or "").strip().upper()
            if not (row.get("consent_ref") or "").strip():
                missed_consent.append(row.get("image_id") or str(path))
            if not label:
                raise SystemExit(f"Row {row.get('image_id')} has no material_label.")
            with Image.open(path) as source:
                tensor = to_tensor(source.convert("RGB")).unsqueeze(0)
            maps = model.features(tensor)
            feature = torch.flatten(model.avgpool(maps), 1)
            unit = torch.nn.functional.normalize(feature, dim=1)[0].numpy()
            score = float(np.sort(reference @ unit)[-5:].mean())
            probability = torch.softmax(model.classifier(feature), dim=1)[0]
            confidence = float(probability.max())
            predicted = labels[int(probability.argmax())]

            if score < threshold:
                outcome, shown = "UNSUPPORTED", None
            elif confidence < args.confidence_threshold:
                outcome, shown = "UNCERTAIN", None
            else:
                outcome, shown = "LABEL", predicted

            supported = label in labels
            accepted = outcome == "LABEL"
            correct = accepted and supported and shown == label

            bucket = by_material[label if supported else "UNSUPPORTED"]
            bucket["total"] += 1
            bucket["accepted"] += int(accepted)
            bucket["correct"] += int(correct)
            bucket["rejected"] += int(not accepted)
            if accepted and supported:
                confusion[label][shown] += 1

            condition = row.get("condition") or "unspecified"
            by_condition[condition]["total"] += 1
            by_condition[condition]["accepted"] += int(accepted)
            by_condition[condition]["correct"] += int(correct)

            details.append({
                "imageId": row.get("image_id", path.name),
                "materialLabel": label,
                "supportedLabel": supported,
                "outcome": outcome,
                "suggestedMaterial": shown,
                "accepted": accepted,
                "correct": correct,
                "rejectionScore": round(score, 4),
                "topSoftmax": round(confidence, 4),
                "condition": condition,
                "lighting": row.get("lighting"),
                "device": row.get("device"),
                "consentRef": row.get("consent_ref"),
            })

    total = len(details)
    accepted = [item for item in details if item["accepted"]]
    correct = sum(1 for item in accepted if item["correct"])
    supported = [item for item in details if item["supportedLabel"]]
    unsupported = [item for item in details if not item["supportedLabel"]]
    supported_accepted = sum(1 for item in supported if item["accepted"])
    unsupported_accepted = sum(1 for item in unsupported if item["accepted"])
    outcomes = Counter(item["outcome"] for item in details)

    result = {
        "modelVersion": metadata.get("modelVersion"),
        "weightsSha256": sha256(run / "model.pt"),
        "referenceFile": reference_path.name,
        "referenceSha256": sha256(reference_path),
        "rejectionThreshold": threshold,
        "confidenceThreshold": args.confidence_threshold,
        "manifest": str(args.manifest),
        "manifestRows": total,
        "rowsWithoutConsent": missed_consent,
        "total": total,
        "accepted": len(accepted),
        "rejected": total - len(accepted),
        "coverage": round(len(accepted) / total, 4),
        "rejectionRate": round((total - len(accepted)) / total, 4),
        "outcomes": {name: outcomes.get(name, 0) for name in OUTCOMES},
        "acceptedAccuracy": round(correct / len(accepted), 4) if accepted else None,
        "acceptedAccuracyWilson95": wilson(correct, len(accepted)),
        "supportedPhotos": len(supported),
        "supportedAccepted": supported_accepted,
        "knownFalseRejectionRate": round(1 - supported_accepted / len(supported), 4)
        if supported else None,
        "unsupportedPhotos": len(unsupported),
        "unsupportedAcceptedAsMaterial": unsupported_accepted,
        "unknownFalseAcceptanceRate": round(unsupported_accepted / len(unsupported), 4)
        if unsupported else None,
        "perMaterial": {
            name: {
                **values,
                "rejectionRate": round(values["rejected"] / values["total"], 4),
                "acceptedAccuracy": round(values["correct"] / values["accepted"], 4)
                if values["accepted"] else None,
            }
            for name, values in sorted(by_material.items())},
        "confusionMatrixAccepted": {
            label: {shown: confusion[label].get(shown, 0) for shown in labels}
            for label in labels},
        "perCondition": {
            name: {**values,
                   "rejectionRate": round(1 - values["accepted"] / values["total"], 4),
                   "acceptedAccuracy": round(values["correct"] / values["accepted"], 4)
                   if values["accepted"] else None}
            for name, values in sorted(by_condition.items())},
        "perPhoto": details,
        "notes": [
            "Only photos with a label are scored for accuracy; rejected photos are not forced into a class.",
            "A field photo is not added to training and not used to choose the threshold.",
            "Report this result only for the consenting participants and conditions recorded in the manifest.",
            "A missing consent reference does not stop the run but is listed in rowsWithoutConsent.",
        ],
    }
    if not unsupported:
        result["unknownFalseAcceptanceRate"] = None
        result["notes"].append(
            "The manifest has no unsupported-material photos, so no false-acceptance rate is reported.")
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps({key: value for key, value in result.items()
                      if key not in ("perPhoto", "confusionMatrixAccepted")}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
