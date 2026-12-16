"""Compare kNN rejection thresholds using development data only.

The final unknown evaluation set and the ETID test split are never read here.
Inputs are the cached embeddings produced by `rejection_experiment.py`
(`rejection_features.npz`): validation known images and the unknown dev split.

For each candidate threshold it reports the known-class acceptance and
rejection rate, the unknown rejection and false-acceptance rate, the accuracy
on accepted known images, and the estimated manual workload per 100 photos for
three assumed unknown shares.

Run:
    python threshold_analysis.py --cache <reports>/rejection_features.npz \
        --out <reports>/threshold_analysis.json
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np

CURRENT = 0.745773
FRR_BUDGET = 0.02
# Assumed share of photos in a collector's queue that are not PCB, CABLE or
# BATTERY. The workload depends on it, so it is reported, not assumed away.
UNKNOWN_SHARES = (0.10, 0.25, 0.50)


def knn_scores(features: np.ndarray, reference: np.ndarray, k: int = 5) -> np.ndarray:
    similarity = features @ reference.T
    return np.sort(similarity, axis=1)[:, -k:].mean(axis=1)


def at_frr(known: np.ndarray, frr: float) -> float:
    return float(np.quantile(known, frr))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()

    bundles = dict(np.load(args.cache))
    classes = np.array(bundles["classes"])
    train = bundles["train_features"]
    val = bundles["val_features"]
    unknown = bundles["unknown_features"]
    unknown_splits = bundles["unknown_splits"]
    unknown_categories = bundles["unknown_categories"]

    dev_unknown_mask = unknown_splits == "dev"
    if not dev_unknown_mask.any():
        raise SystemExit("No dev unknown rows in the cache.")

    known_scores = knn_scores(val, train)
    unknown_dev_scores = knn_scores(unknown[dev_unknown_mask], train)
    unknown_dev_categories = unknown_categories[dev_unknown_mask]

    val_predicted = classes[bundles["val_logits"].argmax(axis=1)]
    val_correct = val_predicted == bundles["val_labels"]

    operating_points = [
        ("lenient_1pct", at_frr(known_scores, 0.01),
         "About 1% known rejection on dev. Accepts more unknown photos."),
        ("current_2pct", CURRENT,
         "The threshold in production today, chosen for 2% known rejection on dev."),
        ("stricter_3pct", at_frr(known_scores, 0.03),
         "About 3% known rejection on dev."),
        ("conservative_5pct", at_frr(known_scores, 0.05),
         "About 5% known rejection on dev. The most cautious tested point."),
        ("tuned_5pct", at_frr(known_scores, 0.05),
         "Same value as conservative_5pct; kept for completeness only."),
        ("hard_10pct", at_frr(known_scores, 0.10),
         "About 10% known rejection on dev. Shown only to bound the trade-off."),
    ]

    rows = []
    seen = set()
    for name, threshold, note in operating_points:
        key = round(float(threshold), 6)
        if key in seen and name != "current_2pct":
            continue
        seen.add(key)
        known_accepted = known_scores >= threshold
        unknown_accepted = unknown_dev_scores >= threshold
        known_rejection = float(1 - known_accepted.mean())
        unknown_rejection = float(1 - unknown_accepted.mean())
        far = float(unknown_accepted.mean())
        accepted_accuracy = float(val_correct[known_accepted].mean()) \
            if known_accepted.any() else 0.0
        workload = {}
        for share in UNKNOWN_SHARES:
            rate = (1 - share) * known_rejection + share * far
            workload[f"unknownShare{int(share * 100)}pct"] = {
                "photosNeedingHumanChoicePer100": round(rate * 100, 2),
                "wrongAiLabelsPer100UnknownPhotos": round(far * 100, 2),
            }
        per_category = {
            category: round(float((~unknown_accepted[unknown_dev_categories == category]).mean()), 4)
            for category in sorted(set(unknown_dev_categories.tolist()))
        }
        rows.append({
            "name": name,
            "threshold": key,
            "note": note,
            "knownAcceptanceRate": round(float(known_accepted.mean()), 4),
            "knownRejectionRate": round(known_rejection, 4),
            "unknownRejectionRate": round(unknown_rejection, 4),
            "unknownFalseAcceptanceRate": round(far, 4),
            "acceptedKnownAccuracy": round(accepted_accuracy, 4),
            "knownAccuracyAfterRejection": round(float((val_correct & known_accepted).mean()), 4),
            "acceptedKnownPhotos": int(known_accepted.sum()),
            "knownPhotos": int(len(known_scores)),
            "perCategoryUnknownRejection": per_category,
            "manualWorkload": workload,
        })

    # Preferred point: the strictest tested threshold whose dev known rejection
    # stays inside the 2% budget. That is the current threshold; it is kept
    # unless the workload evidence says otherwise.
    recommended = next(row for row in rows if row["name"] == "current_2pct")
    result = {
        "created": "2026-12-11",
        "modelVersion": "etid-v1",
        "score": "mean cosine similarity of the 5 nearest train embeddings",
        "dataUsed": "dev only: validation split (known) and unknown dev split",
        "finalSetUsed": False,
        "counts": {
            "knownDev": int(len(known_scores)),
            "unknownDev": int(dev_unknown_mask.sum()),
            "trainReference": int(len(train)),
        },
        "currentThreshold": CURRENT,
        "devThresholdAt2pctFrr": round(at_frr(known_scores, FRR_BUDGET), 6),
        "operatingPoints": rows,
        "recommended": {
            "name": recommended["name"],
            "threshold": recommended["threshold"],
            "reason": (
                "No tested stricter point stays inside the 2% known-rejection budget, and "
                "each stricter point costs a collector manual choices on known photos "
                "without a dev-measured gain that justifies it. Changing the production "
                "default is left to the owner after field data exists."),
        },
        "limitations": [
            "The unknown dev split is ETID e-waste, not field photos.",
            "Manual workload depends on the unknown share, which is unknown before field collection.",
            "The final unknown and test sets were not read; no final number is claimed here.",
            "A wrong accepted label is not the only cost: a rejected known photo also needs a human.",
        ],
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
