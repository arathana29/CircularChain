"""Compare open-set rejection methods for the etid-v1 classifier.

Sets used:

  * reference / tuning knowns: prepared train and val (ETID supported classes),
  * held-out knowns: prepared test,
  * unknown dev: ETID Keyboard/Laptop/Mobile/Mouse images assigned to dev,
  * unknown final: the other half of those images.

Thresholds are chosen only on dev (known val + unknown dev). The final test and
unknown-final sets are opened once, after the rule is fixed.

Methods (score = "how known does this look", higher is more known):

  * msp        - maximum softmax probability,
  * neg_entropy- sum p log p (negative Shannon entropy),
  * energy     - logsumexp of the logits (energy with temperature 1),
  * centroid   - cosine similarity to the nearest class centroid of train,
  * knn        - mean cosine similarity of the 5 nearest train images.

The selected rule keeps known rejection at or below 2% on dev and maximises
unknown rejection. If the best rule is the AND of msp and knn, both thresholds
are reported.

Run:
    python rejection_experiment.py --run <run> --data <prepared> \
        --unknowns <unknown-eval> --out <reports>
"""

from __future__ import annotations

import argparse
import csv
import json
from pathlib import Path
from typing import Dict, List

import numpy as np
import torch
import torchvision
from PIL import Image
from torchvision import transforms

IMAGENET_MEAN = (0.485, 0.456, 0.406)
IMAGENET_STD = (0.229, 0.224, 0.225)
FRR_BUDGET = 0.02
CANDIDATE_FRRS = (0.01, 0.02, 0.05)


def load_model(run: Path):
    metadata = json.loads((run / "metadata.json").read_text(encoding="utf-8"))
    labels = [str(label).upper() for label in metadata["labels"]]
    model = torchvision.models.mobilenet_v3_small(weights=None)
    model.classifier[-1] = torch.nn.Linear(model.classifier[-1].in_features,
                                           len(labels))
    state = torch.load(run / "model.pt", map_location="cpu", weights_only=True)
    model.load_state_dict(state)
    model.eval()
    for parameter in model.parameters():
        parameter.requires_grad_(False)
    model.to(torch.device("cuda" if torch.cuda.is_available() else "cpu"))
    return model, labels, metadata


def transform(size: int):
    return transforms.Compose([
        transforms.Resize(256),
        transforms.CenterCrop(size),
        transforms.ToTensor(),
        transforms.Normalize(IMAGENET_MEAN, IMAGENET_STD),
    ])


def embed(model, paths: List[Path], size: int, batch_size: int = 48):
    to_tensor = transform(size)
    device = next(model.parameters()).device
    features, logits = [], []
    with torch.no_grad():
        for start in range(0, len(paths), batch_size):
            batch = []
            for path in paths[start:start + batch_size]:
                with Image.open(path) as image:
                    batch.append(to_tensor(image.convert("RGB")))
            inputs = torch.stack(batch).to(device)
            maps = model.features(inputs)
            pooled = torch.flatten(model.avgpool(maps), 1)
            features.append(pooled.cpu().numpy())
            logits.append(model.classifier(pooled).cpu().numpy())
            if start % 960 == 0:
                print(f"  {start + len(batch)}/{len(paths)}", flush=True)
    vectors = np.concatenate(features).astype(np.float32)
    vectors /= np.linalg.norm(vectors, axis=1, keepdims=True)
    return vectors, np.concatenate(logits).astype(np.float32)


def read_manifest(path: Path) -> List[dict]:
    with path.open(newline="", encoding="utf-8") as handle:
        return list(csv.DictReader(handle))


def prepared_split(root: Path, split: str) -> tuple[List[Path], np.ndarray]:
    rows = [row for row in read_manifest(root / "manifest.csv")
            if row["split"] == split]
    rows.sort(key=lambda row: row["path"])
    paths = [root / row["path"] for row in rows]
    labels = np.array([row["class"].upper() for row in rows])
    return paths, labels


def build_cache(run: Path, data: Path, unknowns: Path, cache: Path) -> dict:
    model, labels, metadata = load_model(run)
    size = int(metadata.get("inputSize", 224))
    bundles: Dict[str, dict] = {}

    train_paths, train_labels = prepared_split(data, "train")
    val_paths, val_labels = prepared_split(data, "val")
    test_paths, test_labels = prepared_split(data, "test")
    unknown_rows = [row for row in read_manifest(unknowns / "manifest.csv")
                    if row["condition"] == "original" and row["split"] in ("dev", "final")]
    unknown_rows.sort(key=lambda row: row["path"])
    unknown_paths = [Path(row["path"]) for row in unknown_rows]
    unknown_labels = np.array([row["label"] for row in unknown_rows])
    unknown_splits = np.array([row["split"] for row in unknown_rows])
    unknown_categories = np.array([row["category"] for row in unknown_rows])

    for name, paths, labels_array in (
            ("train", train_paths, train_labels),
            ("val", val_paths, val_labels),
            ("test", test_paths, test_labels),
            ("unknown", unknown_paths, unknown_labels)):
        print(f"embedding {name}: {len(paths)}")
        vectors, logits = embed(model, paths, size)
        bundles[f"{name}_features"] = vectors
        bundles[f"{name}_logits"] = logits
        bundles[f"{name}_labels"] = labels_array
    bundles["unknown_splits"] = unknown_splits
    bundles["unknown_categories"] = unknown_categories
    bundles["classes"] = np.array(labels)

    cache.parent.mkdir(parents=True, exist_ok=True)
    np.savez_compressed(cache, **bundles)
    print(f"wrote {cache}")
    return bundles


# ----------------------------------------------------------------------
# scores and metrics
# ----------------------------------------------------------------------

def softmax(logits: np.ndarray) -> np.ndarray:
    shifted = logits - logits.max(axis=1, keepdims=True)
    exp = np.exp(shifted)
    return exp / exp.sum(axis=1, keepdims=True)


def scores(features: np.ndarray, logits: np.ndarray,
           centroids: np.ndarray, reference: np.ndarray) -> Dict[str, np.ndarray]:
    probability = softmax(logits)
    msp = probability.max(axis=1)
    neg_entropy = (probability * np.log(np.clip(probability, 1e-12, 1.0))).sum(axis=1)
    energy = np.log(np.exp(logits - logits.max(axis=1, keepdims=True)).sum(axis=1)) \
        + logits.max(axis=1)

    centroid_sim = features @ centroids.T
    centroid = centroid_sim.max(axis=1)
    knn_sim = features @ reference.T
    k = min(5, reference.shape[0])
    knn = np.sort(knn_sim, axis=1)[:, -k:].mean(axis=1)
    return {"msp": msp, "neg_entropy": neg_entropy, "energy": energy,
            "centroid": centroid, "knn": knn}


def auc(known: np.ndarray, unknown: np.ndarray) -> float:
    """Probability that a known score is above an unknown score (ties 0.5)."""
    combined = np.concatenate([known, unknown])
    order = combined.argsort(kind="mergesort")
    ranks = np.empty(len(combined), dtype=np.float64)
    ranks[order] = np.arange(1, len(combined) + 1)
    # average ranks for ties
    sorted_values = combined[order]
    start = 0
    for index in range(1, len(sorted_values) + 1):
        if index == len(sorted_values) or sorted_values[index] != sorted_values[start]:
            if index - start > 1:
                ranks[order[start:index]] = (start + 1 + index) / 2.0
            start = index
    known_rank_sum = ranks[:len(known)].sum()
    return float((known_rank_sum - len(known) * (len(known) + 1) / 2)
                 / (len(known) * len(unknown)))


def threshold_at_frr(known: np.ndarray, frr: float) -> float:
    return float(np.quantile(known, frr))


def apply_threshold(score: np.ndarray, threshold: float) -> np.ndarray:
    return score >= threshold


def metrics(known_score, known_correct, unknown_score, categories,
            threshold, frr_budget=FRR_BUDGET) -> dict:
    accepted_known = apply_threshold(known_score, threshold)
    accepted_unknown = apply_threshold(unknown_score, threshold)
    frr = float(1 - accepted_known.mean())
    unknown_rejection = float(1 - accepted_unknown.mean())
    known_accuracy = float(known_correct.mean())
    known_accuracy_rejected = float((known_correct & accepted_known).mean())
    accepted_accuracy = float(known_correct[accepted_known].mean()) \
        if accepted_known.any() else 0.0
    per_category = {}
    for category in sorted(set(categories.tolist())):
        mask = categories == category
        per_category[category] = {
            "count": int(mask.sum()),
            "rejected": float((~accepted_unknown[mask]).mean()),
        }
    return {
        "threshold": round(float(threshold), 6),
        "knownRejectionRate": round(frr, 4),
        "knownRejectionRateWithinBudget": frr <= frr_budget + 1e-9,
        "unknownRejectionRate": round(unknown_rejection, 4),
        "falseAcceptanceRate": round(float(accepted_unknown.mean()), 4),
        "falseRejectionRate": round(frr, 4),
        "knownAccuracyWithoutRejection": round(known_accuracy, 4),
        "knownAccuracyAfterRejection": round(known_accuracy_rejected, 4),
        "acceptedKnownAccuracy": round(accepted_accuracy, 4),
        "knownAccepted": int(accepted_known.sum()),
        "unknownAccepted": int(accepted_unknown.sum()),
        "perCategoryUnknownRejection": per_category,
    }


def tune(dev_known, dev_unknown, categories_dev, frr: float) -> dict:
    threshold = threshold_at_frr(dev_known, frr)
    return metrics(dev_known, np.ones(len(dev_known), bool), dev_unknown,
                   categories_dev, threshold, frr_budget=frr)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--run", required=True, type=Path)
    parser.add_argument("--data", required=True, type=Path)
    parser.add_argument("--unknowns", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--cache", type=Path, default=None)
    parser.add_argument("--reuse-cache", action="store_true")
    args = parser.parse_args()

    args.out.mkdir(parents=True, exist_ok=True)
    cache = args.cache or (args.out / "rejection_features.npz")
    if args.reuse_cache and cache.exists():
        bundles = dict(np.load(cache))
        print(f"loaded cache {cache}")
    else:
        bundles = build_cache(args.run.resolve(), args.data.resolve(),
                              args.unknowns.resolve(), cache)

    classes = list(bundles["classes"])
    train_features = bundles["train_features"]
    train_labels = bundles["train_labels"]
    centroids = np.stack([
        train_features[train_labels == code].mean(axis=0) for code in classes])
    centroids /= np.linalg.norm(centroids, axis=1, keepdims=True)

    def score_set(prefix: str) -> Dict[str, np.ndarray]:
        return scores(bundles[f"{prefix}_features"], bundles[f"{prefix}_logits"],
                      centroids, train_features)

    val_scores = score_set("val")
    test_scores = score_set("test")
    unknown_scores = score_set("unknown")
    unknown_splits = bundles["unknown_splits"]
    categories = bundles["unknown_categories"]
    dev_mask = unknown_splits == "dev"
    final_mask = unknown_splits == "final"

    val_pred = bundles["val_logits"].argmax(axis=1)
    val_correct = np.array(classes)[val_pred] == bundles["val_labels"]
    test_pred = bundles["test_logits"].argmax(axis=1)
    test_correct = np.array(classes)[test_pred] == bundles["test_labels"]

    methods = list(val_scores.keys())
    dev_rows = {}
    for method in methods:
        row = {"aucDev": round(auc(val_scores[method], unknown_scores[method][dev_mask]), 4)}
        for frr in CANDIDATE_FRRS:
            threshold = threshold_at_frr(val_scores[method], frr)
            accepted_known = val_scores[method] >= threshold
            accepted_unknown = unknown_scores[method][dev_mask] >= threshold
            row[f"frr{int(frr * 100)}"] = {
                "threshold": round(float(threshold), 6),
                "knownRejectionRate": round(float(1 - accepted_known.mean()), 4),
                "unknownRejectionRate": round(float(1 - accepted_unknown.mean()), 4),
            }
        dev_rows[method] = row

    # Fixed selection rule, chosen before looking at final data.
    selection = []
    for method in methods:
        threshold = threshold_at_frr(val_scores[method], FRR_BUDGET)
        unknown_rejection = float((unknown_scores[method][dev_mask] < threshold).mean())
        selection.append((unknown_rejection, auc(val_scores[method],
                                                 unknown_scores[method][dev_mask]),
                          method, threshold))
    selection.sort(reverse=True)
    best_dev_rejection, best_dev_auc, best_method, best_threshold = selection[0]

    # Combined rule: accept only when both msp and knn pass their 2% thresholds.
    msp_threshold = threshold_at_frr(val_scores["msp"], FRR_BUDGET)
    knn_threshold = threshold_at_frr(val_scores["knn"], FRR_BUDGET)
    combined_dev_known = (val_scores["msp"] >= msp_threshold) & \
                         (val_scores["knn"] >= knn_threshold)
    combined_dev_unknown = (unknown_scores["msp"][dev_mask] >= msp_threshold) & \
                           (unknown_scores["knn"][dev_mask] >= knn_threshold)
    combined_frr = float(1 - combined_dev_known.mean())
    combined_unknown_rejection = float(1 - combined_dev_unknown.mean())

    use_combined = combined_unknown_rejection > best_dev_rejection and \
        combined_frr <= FRR_BUDGET + 1e-9
    if use_combined:
        selected = "msp_and_knn"
    else:
        selected = best_method

    # ---- one evaluation on the untouched final sets ---------------------
    def evaluate(method: str) -> dict:
        if method == "msp_and_knn":
            accepted_known = (test_scores["msp"] >= msp_threshold) & \
                             (test_scores["knn"] >= knn_threshold)
            accepted_unknown = (unknown_scores["msp"][final_mask] >= msp_threshold) & \
                               (unknown_scores["knn"][final_mask] >= knn_threshold)
            threshold_note = {"msp": round(msp_threshold, 6),
                              "knn": round(knn_threshold, 6)}
            frr = float(1 - accepted_known.mean())
            unknown_rejection = float(1 - accepted_unknown.mean())
            per_category = {}
            for category in sorted(set(categories[final_mask].tolist())):
                mask = categories[final_mask] == category
                per_category[category] = {
                    "count": int(mask.sum()),
                    "rejected": float((~accepted_unknown[mask]).mean())}
            return {
                "thresholds": threshold_note,
                "knownRejectionRate": round(frr, 4),
                "unknownRejectionRate": round(unknown_rejection, 4),
                "falseAcceptanceRate": round(float(accepted_unknown.mean()), 4),
                "falseRejectionRate": round(frr, 4),
                "knownAccuracyWithoutRejection": round(float(test_correct.mean()), 4),
                "knownAccuracyAfterRejection": round(
                    float((test_correct & accepted_known).mean()), 4),
                "acceptedKnownAccuracy": round(
                    float(test_correct[accepted_known].mean()), 4)
                if accepted_known.any() else 0.0,
                "knownAccepted": int(accepted_known.sum()),
                "knownTotal": int(len(accepted_known)),
                "unknownAccepted": int(accepted_unknown.sum()),
                "unknownTotal": int(len(accepted_unknown)),
                "perCategoryUnknownRejection": per_category,
                "auroc": round(auc(test_scores["msp"], unknown_scores["msp"][final_mask]), 4),
                "aurocNote": "reported for the selected rule; see per-method table",
            }
        threshold = threshold_at_frr(val_scores[method], FRR_BUDGET)
        row = metrics(test_scores[method], test_correct,
                      unknown_scores[method][final_mask],
                      categories[final_mask], threshold)
        row["thresholds"] = {"score": round(threshold, 6)}
        row["knownTotal"] = int(len(test_correct))
        row["unknownTotal"] = int(final_mask.sum())
        row["auroc"] = round(auc(test_scores[method], unknown_scores[method][final_mask]), 4)
        return row

    final_selected = evaluate(selected)

    final_per_method = {}
    for method in methods:
        threshold = threshold_at_frr(val_scores[method], FRR_BUDGET)
        accepted_known = test_scores[method] >= threshold
        accepted_unknown = unknown_scores[method][final_mask] >= threshold
        final_per_method[method] = {
            "threshold": round(float(threshold), 6),
            "knownRejectionRate": round(float(1 - accepted_known.mean()), 4),
            "unknownRejectionRate": round(float(1 - accepted_unknown.mean()), 4),
            "falseAcceptanceRate": round(float(accepted_unknown.mean()), 4),
            "knownAccuracyAfterRejection": round(
                float((test_correct & accepted_known).mean()), 4),
            "auroc": round(auc(test_scores[method], unknown_scores[method][final_mask]), 4),
            "perCategoryUnknownRejection": {
                category: round(float(
                    (~accepted_unknown[categories[final_mask] == category]).mean()), 4)
                for category in sorted(set(categories[final_mask].tolist()))
            },
        }

    # Synthetic probes are not materials; report them separately.
    probe_rows = [row for row in read_manifest(args.unknowns / "manifest.csv")
                  if row["split"] == "probes"]
    probe_result = None
    if probe_rows:
        probe_paths = [Path(row["path"]) for row in probe_rows]
        probe_features, probe_logits = embed(
            *load_model(args.run.resolve())[:1], probe_paths,
            int(json.loads((args.run / "metadata.json").read_text())["inputSize"]))
        # embed() returns (vectors, logits); rebuild scores with the same references
        probe_scores = scores(probe_features, probe_logits, centroids, train_features)
        if selected == "msp_and_knn":
            accepted = (probe_scores["msp"] >= msp_threshold) & \
                       (probe_scores["knn"] >= knn_threshold)
        else:
            accepted = probe_scores[selected] >= \
                threshold_at_frr(val_scores[selected], FRR_BUDGET)
        probe_result = {
            "count": len(probe_rows),
            "acceptedAsMaterial": int(accepted.sum()),
            "acceptedRate": round(float(accepted.mean()), 4),
        }

    result = {
        "modelVersion": "etid-v1",
        "created": "2026-12-11",
        "selectionRule": (
            f"Maximise unknown rejection on the dev sets while keeping known "
            f"rejection at or below {FRR_BUDGET:.0%}; the final sets were not used."),
        "selectedMethod": selected,
        "selectedDevUnknownRejection": round(best_dev_rejection, 4),
        "selectedDevAuc": round(best_dev_auc, 4),
        "combinedDev": {
            "thresholds": {"msp": round(msp_threshold, 6),
                           "knn": round(knn_threshold, 6)},
            "knownRejectionRate": round(combined_frr, 4),
            "unknownRejectionRate": round(combined_unknown_rejection, 4),
        },
        "dev": dev_rows,
        "selectedFinal": final_selected,
        "finalPerMethod": final_per_method,
        "syntheticProbes": probe_result,
        "counts": {
            "referenceTrain": int(len(train_labels)),
            "knownVal": int(len(val_correct)),
            "knownTest": int(len(test_correct)),
            "unknownDev": int(dev_mask.sum()),
            "unknownFinal": int(final_mask.sum()),
        },
        "limitations": [
            "Unknown examples come from the same ETID collection, not CircularChain field photos.",
            "Keyboard, Laptop, Mobile and Mouse are visually related to the supported classes, so this is a hard but in-domain test.",
            "Near-duplicate images may cross the dev/final boundary; thresholds are not tuned on final, but the split is not group-aware.",
            "Synthetic probes are not materials and must not be read as unknown-material accuracy.",
        ],
    }
    (args.out / "rejection_evaluation.json").write_text(
        json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
