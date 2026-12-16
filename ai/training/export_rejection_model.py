"""Export the selected rejection rule for the inference service.

Reads the cached train embeddings from rejection_experiment.py, writes a
normalised reference matrix and records the chosen method, k and threshold in
metadata.json (both the run folder and the inference-service copy).

It does not change the model weights. It refuses to write if the experiment
report does not select the k-nearest-neighbour rule.

Run:
    python export_rejection_model.py \
        --cache <reports>/rejection_features.npz \
        --report <reports>/rejection_evaluation.json \
        --run <runs>/etid-v1 --service <ai>/inference-service/models
"""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

import numpy as np


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--report", required=True, type=Path)
    parser.add_argument("--run", required=True, type=Path)
    parser.add_argument("--service", required=True, type=Path)
    args = parser.parse_args()

    evaluation = json.loads(args.report.read_text(encoding="utf-8"))
    if evaluation.get("selectedMethod") != "knn":
        raise SystemExit("The selected method is not knn; update the service instead.")

    cache = np.load(args.cache)
    reference = cache["train_features"].astype(np.float32)
    labels = np.array([str(label).upper() for label in cache["train_labels"]])
    norms = np.linalg.norm(reference, axis=1, keepdims=True)
    reference = reference / norms

    args.service.mkdir(parents=True, exist_ok=True)
    reference_path = args.service / "reference_embeddings.npz"
    np.savez_compressed(reference_path, vectors=reference, labels=labels)

    final = evaluation["selectedFinal"]
    threshold = float(final["thresholds"]["score"])
    metadata_patch = {
        "rejection": {
            "method": "knn_cosine",
            "score": "mean cosine similarity of the 5 nearest training embeddings",
            "k": 5,
            "threshold": threshold,
            "referenceFile": "reference_embeddings.npz",
            "referenceImages": int(reference.shape[0]),
            "embeddingSize": int(reference.shape[1]),
            "selectedOn": "dev unknown set (ETID Keyboard/Laptop/Mobile/Mouse)",
            "targetKnownRejectionRate": 0.02,
            "measuredFinal": {
                "knownRejectionRate": final["knownRejectionRate"],
                "unknownRejectionRate": final["unknownRejectionRate"],
                "falseAcceptanceRate": final["falseAcceptanceRate"],
                "auroc": final["auroc"],
                "unknownImages": final["unknownTotal"],
            },
            "limitation": "Detection is partial. About 15% of ETID unknown images still pass, and field photos are untested.",
        }
    }

    for folder in (args.run, args.service):
        path = folder / "metadata.json"
        metadata = json.loads(path.read_text(encoding="utf-8"))
        metadata["rejection"] = metadata_patch["rejection"]
        path.write_text(json.dumps(metadata, indent=2), encoding="utf-8")
        print(f"updated {path}")

    print(json.dumps({
        "reference": str(reference_path),
        "referenceSha256": sha256(reference_path),
        "shape": list(reference.shape),
        "threshold": threshold,
        "metadataSha256": sha256(args.service / "metadata.json"),
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
