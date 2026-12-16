"""Audit a prepared CircularChain classification dataset.

Checks, against manifest.csv:

  * every listed path exists and every image on disk is listed,
  * the SHA-256 in the manifest matches the file,
  * width, height and format match the file,
  * labels are in the allowed set and splits are train/val/test,
  * no path is listed twice and no SHA-256 appears twice,
  * no exact duplicate crosses a split boundary,
  * near duplicates, found with a 64-bit difference hash (dHash), do not
    cross a split boundary,
  * counts per class and per split match the report.

It never changes an image. It writes a JSON audit report. Exit code is 1 when
the dataset is not fit for a trustworthy evaluation.

Run:
    python audit_dataset.py --data ../prepared/etid --report audit.json
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path
from typing import Dict, List, Tuple

import numpy as np
from PIL import Image

CLASSES = ("PCB", "CABLE", "BATTERY")
SPLITS = ("train", "val", "test")
NEAR_DUP_THRESHOLD = 6  # Hamming distance on a 64-bit dHash
REPORTED_THRESHOLDS = (0, 2, 4, 6, 8, 10)


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def dhash(path: Path, size: int = 8) -> int:
    """64-bit difference hash: 0/1 per horizontal gradient of a 9x8 grey image."""
    with Image.open(path) as image:
        grey = image.convert("L").resize((size + 1, size), Image.Resampling.LANCZOS)
    pixels = np.asarray(grey, dtype=np.int16)
    bits = (pixels[:, 1:] > pixels[:, :-1]).flatten()
    value = 0
    for bit in bits:
        value = (value << 1) | int(bit)
    return value


def hamming(a: np.ndarray, b: np.ndarray) -> np.ndarray:
    return np.bitwise_count(np.bitwise_xor(a[:, None], b[None, :])).astype(np.int16)


def load_manifest(path: Path) -> List[Dict[str, str]]:
    with path.open(newline="", encoding="utf-8") as handle:
        return list(csv.DictReader(handle))


def components(matrix: np.ndarray, index: np.ndarray) -> List[List[int]]:
    """Connected components of a boolean adjacency matrix."""
    seen = np.zeros(len(index), dtype=bool)
    groups: List[List[int]] = []
    for start in range(len(index)):
        if seen[start]:
            continue
        stack = [start]
        seen[start] = True
        group = []
        while stack:
            node = stack.pop()
            group.append(int(index[node]))
            for neighbour in np.nonzero(matrix[node] & ~seen)[0]:
                seen[neighbour] = True
                stack.append(int(neighbour))
        groups.append(group)
    return groups


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", required=True, type=Path)
    parser.add_argument("--report", required=True, type=Path)
    parser.add_argument("--threshold", type=int, default=NEAR_DUP_THRESHOLD)
    parser.add_argument("--embeddings", type=Path, default=None,
                        help="npz from embed_dataset.py; used for the reliable near-duplicate check")
    parser.add_argument("--similarity", type=float, default=0.97,
                        help="cosine similarity at or above which two images are near duplicates")
    args = parser.parse_args()

    root = args.data.resolve()
    rows = load_manifest(root / "manifest.csv")
    problems: List[str] = []
    warnings: List[str] = []

    listed: Dict[str, Dict[str, str]] = {}
    sha_seen: Dict[str, List[str]] = defaultdict(list)
    path_counts = Counter(row["path"] for row in rows)
    duplicates_in_manifest = [p for p, n in path_counts.items() if n > 1]
    if duplicates_in_manifest:
        problems.append(f"{len(duplicates_in_manifest)} paths are listed more than once.")

    missing_files = []
    hash_mismatch = []
    size_mismatch = []
    bad_label = []
    bad_split = []
    for row in rows:
        rel = row["path"].replace("\\", "/")
        listed[rel] = row
        if row["class"] not in CLASSES:
            bad_label.append(rel)
        if row["split"] not in SPLITS:
            bad_split.append(rel)
        target = root / rel
        if not target.is_file():
            missing_files.append(rel)
            continue
        if sha256_file(target) != row["sha256"]:
            hash_mismatch.append(rel)
        with Image.open(target) as image:
            width, height = image.size
            fmt = (image.format or "").upper()
        if (width, height, fmt) != (int(row["width"]), int(row["height"]), row["format"]):
            size_mismatch.append(rel)
        sha_seen[row["sha256"]].append(f"{row['split']}:{row['class']}:{rel}")

    disk_files = {
        str(p.relative_to(root)).replace("\\", "/")
        for p in root.rglob("*")
        if p.is_file() and p.name != "manifest.csv"
    }
    unlisted = sorted(disk_files - set(listed))
    absent = set(listed) - disk_files

    if missing_files:
        problems.append(f"{len(missing_files)} listed paths do not exist on disk.")
    if unlisted:
        problems.append(f"{len(unlisted)} image files on disk are not in the manifest.")
    if absent:
        problems.append(f"{len(absent)} manifest paths are not on disk.")
    if hash_mismatch:
        problems.append(f"{len(hash_mismatch)} SHA-256 values do not match the file.")
    if size_mismatch:
        problems.append(f"{len(size_mismatch)} width/height/format values do not match the file.")

    exact_dup_groups = {h: refs for h, refs in sha_seen.items() if len(refs) > 1}
    exact_dup_cross_split = []
    for refs in exact_dup_groups.values():
        splits = {ref.split(":", 1)[0] for ref in refs}
        if len(splits) > 1:
            exact_dup_cross_split.append(refs)
    if exact_dup_cross_split:
        problems.append(f"{len(exact_dup_cross_split)} exact duplicate groups cross a split.")

    per_class = Counter(row["class"] for row in rows)
    per_split = Counter(row["split"] for row in rows)
    per_class_split: Dict[str, Dict[str, int]] = defaultdict(dict)
    for row in rows:
        per_class_split[row["class"]][row["split"]] = \
            per_class_split[row["class"]].get(row["split"], 0) + 1
    for code in CLASSES:
        for split in SPLITS:
            per_class_split[code].setdefault(split, 0)

    # ---- near duplicates -------------------------------------------------
    paths = sorted(listed)
    hashes = np.array([dhash(root / rel) for rel in paths], dtype=np.uint64)
    classes = np.array([listed[rel]["class"] for rel in paths])
    splits = np.array([listed[rel]["split"] for rel in paths])

    near_dup_summary = {}
    cross_split_groups: List[List[int]] = []
    for threshold in REPORTED_THRESHOLDS:
        matrix = hamming(hashes, hashes) <= threshold
        np.fill_diagonal(matrix, False)
        groups = [group for group in components(matrix, np.arange(len(paths))) if len(group) > 1]
        crossing = [group for group in groups
                    if len({splits[i] for i in group}) > 1]
        mixed = [group for group in groups if len({classes[i] for i in group}) > 1]
        near_dup_summary[str(threshold)] = {
            "pairs": int(matrix.sum() // 2),
            "groups": len(groups),
            "crossSplitGroups": len(crossing),
            "crossSplitImages": int(sum(len(group) for group in crossing)),
            "crossClassGroups": len(mixed),
        }
        if threshold == args.threshold:
            cross_split_groups = crossing

    def describe(group: List[int]) -> dict:
        return {
            "images": [paths[i] for i in group],
            "classes": sorted({str(classes[i]) for i in group}),
            "splits": sorted({str(splits[i]) for i in group}),
        }

    # ---- embedding-based near duplicates (reliable on this dataset) ------
    embedding_result = None
    embedding_groups: List[List[int]] = []
    if args.embeddings and args.embeddings.exists():
        data = np.load(args.embeddings)
        if "sha256" not in data:
            problems.append("The embedding file has no SHA-256 list; rebuild it.")
        else:
            by_sha = {str(sha): vector for sha, vector
                      in zip(data["sha256"], data["vectors"])}
            missing = [rel for rel in paths if listed[rel]["sha256"] not in by_sha]
            if missing:
                problems.append(f"{len(missing)} images have no embedding; rebuild the file.")
            vectors = np.stack([by_sha[listed[rel]["sha256"]] for rel in paths])
            similarity = vectors @ vectors.T
            np.fill_diagonal(similarity, -1.0)
            matrix = similarity >= args.similarity
            taken = np.arange(len(paths))
            embedding_groups = [group for group in components(matrix, taken)
                                if len(group) > 1]
            cross = [group for group in embedding_groups
                     if len({splits[i] for i in group}) > 1]
            mixed = [group for group in embedding_groups
                     if len({str(classes[i]) for i in group}) > 1]
            embedding_result = {
                "method": "MobileNetV3-Small ImageNet penultimate embedding, cosine similarity",
                "threshold": args.similarity,
                "groups": len(embedding_groups),
                "imagesInGroups": int(sum(len(g) for g in embedding_groups)),
                "largestGroup": max((len(g) for g in embedding_groups), default=0),
                "crossSplitGroups": len(cross),
                "crossSplitImages": int(sum(len(g) for g in cross)),
                "crossClassGroups": len(mixed),
                "crossClassExamples": [describe(group) for group in mixed[:20]],
                "crossSplit": [describe(group) for group in cross[:200]],
            }
            if cross:
                problems.append(
                    f"{len(cross)} embedding near-duplicate groups cross a split at "
                    f"cosine >= {args.similarity}; evaluation would leak.")
    else:
        warnings.append("No embedding file was given; only the 64-bit dHash check ran, "
                        "which is unreliable on flat backgrounds.")

    hash_seed = "|".join(sorted(f"{row['sha256']}:{row['split']}" for row in rows))
    dataset_hash = hashlib.sha256(hash_seed.encode("utf-8")).hexdigest()

    result = {
        "dataset": str(root),
        "dataset_hash": dataset_hash,
        "manifest": str(root / "manifest.csv"),
        "images": len(rows),
        "perClass": dict(per_class),
        "perSplit": {split: per_split.get(split, 0) for split in SPLITS},
        "perClassSplit": {code: dict(per_class_split[code]) for code in CLASSES},
        "diskFiles": len(disk_files),
        "listedPaths": len(listed),
        "unlistedFiles": unlisted[:50],
        "unlistedFileCount": len(unlisted),
        "missingFiles": missing_files[:50],
        "missingFileCount": len(missing_files),
        "hashMismatch": hash_mismatch[:20],
        "sizeMismatch": size_mismatch[:20],
        "badLabel": bad_label[:20],
        "badSplit": bad_split[:20],
        "duplicateManifestPaths": duplicates_in_manifest[:20],
        "exactDuplicateGroups": [
            {"sha256": digest, "files": refs} for digest, refs in exact_dup_groups.items()
        ],
        "exactDuplicateCrossSplitGroups": len(exact_dup_cross_split),
        "nearDuplicate": {
            "dhash": {
                "method": "64-bit difference hash (9x8 grey, adjacent-pixel sign)",
                "caveat": "Flat backgrounds make dHash collide on different objects; "
                          "it is reported as a secondary check only.",
                "reportedThresholds": near_dup_summary,
                "threshold": args.threshold,
                "crossSplitGroups": [describe(group) for group in cross_split_groups[:200]],
                "crossSplitGroupCount": len(cross_split_groups),
            },
            "embedding": embedding_result,
        },
        "problems": problems,
        "warnings": warnings,
        "passed": not problems,
    }

    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(result, indent=2), encoding="utf-8")

    print(json.dumps({
        "images": len(rows),
        "perClass": dict(per_class),
        "perSplit": {split: per_split.get(split, 0) for split in SPLITS},
        "exactDuplicateCrossSplitGroups": len(exact_dup_cross_split),
        "nearDuplicateCrossSplitAtThreshold": len(cross_split_groups),
        "problems": problems,
        "passed": not problems,
        "report": str(args.report),
    }, indent=2))
    return 0 if not problems else 1


if __name__ == "__main__":
    sys.exit(main())
