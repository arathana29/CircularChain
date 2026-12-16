"""Rebuild a prepared dataset split so near-duplicate groups never cross splits.

Why: prepare_dataset.py removes exact duplicates only. Near duplicates (the
same object photographed twice, video frames of one item, a re-encode) can
still land in train and test. That leaks information and makes the test score
untrustworthy.

Method: MobileNetV3-Small ImageNet embeddings (embed_dataset.py), cosine
similarity >= 0.97, connected groups. dHash is not used: the ETID photos share
flat green-conveyor and white backgrounds, so dHash collides on different
objects and misses real re-encodes.

This script reassigns whole groups to train/val/test with the original
70/15/15 class targets, moves the files, regenerates manifest.csv and writes a
movement log. It never deletes an image and never changes a label.

    python fix_split.py --data ../prepared/etid --embeddings embeddings.npz \
        --report resplit.json --dry-run
"""

from __future__ import annotations

import argparse
import csv
import json
import random
import shutil
from collections import Counter, defaultdict
from pathlib import Path
from typing import Dict, List

import numpy as np

SPLITS = ("train", "val", "test")
MANIFEST_FIELDS = ["path", "sha256", "class", "split", "width", "height",
                   "format", "origin", "license", "consent_ref"]


class UnionFind:
    def __init__(self, size: int):
        self.parent = list(range(size))

    def find(self, node: int) -> int:
        while self.parent[node] != node:
            self.parent[node] = self.parent[self.parent[node]]
            node = self.parent[node]
        return node

    def union(self, a: int, b: int) -> None:
        root_a, root_b = self.find(a), self.find(b)
        if root_a != root_b:
            self.parent[max(root_a, root_b)] = min(root_a, root_b)


def split_targets(total: int) -> tuple[int, int, int]:
    test = max(1, round(total * 0.15)) if total >= 5 else 0
    val = max(1, round(total * 0.15)) if total >= 5 else 0
    return total - val - test, val, test


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", required=True, type=Path)
    parser.add_argument("--embeddings", required=True, type=Path)
    parser.add_argument("--report", required=True, type=Path)
    parser.add_argument("--similarity", type=float, default=0.97)
    parser.add_argument("--seed", type=int, default=1337)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    root = args.data.resolve()
    with (root / "manifest.csv").open(newline="", encoding="utf-8") as handle:
        rows = list(csv.DictReader(handle))
    rows.sort(key=lambda row: row["path"])

    data = np.load(args.embeddings)
    if list(data["paths"]) != [row["path"] for row in rows]:
        raise SystemExit("The embedding file does not match the manifest order.")
    vectors = data["vectors"]
    similarity = vectors @ vectors.T
    np.fill_diagonal(similarity, -1.0)

    classes = np.array([row["class"] for row in rows])
    union = UnionFind(len(rows))
    for a, b in np.argwhere(np.triu(similarity >= args.similarity, 1)):
        # Group near duplicates even across classes: a conflicting label must
        # not sit in two splits.
        union.union(int(a), int(b))

    groups: Dict[int, List[int]] = defaultdict(list)
    for index in range(len(rows)):
        groups[union.find(index)].append(index)

    per_class_target = {code: split_targets(sum(1 for row in rows if row["class"] == code))
                        for code in sorted(set(classes.tolist()))}
    filled = {code: {split: 0 for split in SPLITS} for code in per_class_target}

    rng = random.Random(args.seed)
    ordered = sorted(groups.values(), key=lambda group: (-len(group), rng.random()))
    assignment: Dict[int, str] = {}
    for group in ordered:
        code = Counter(classes[index] for index in group).most_common(1)[0][0]
        best_split, best_score = "train", None
        for split_index, split in enumerate(SPLITS):
            target = per_class_target[code][split_index]
            deficit = target - filled[code][split]
            score = (deficit / max(target, 1), deficit, -split_index)
            if best_score is None or score > best_score:
                best_score, best_split = score, split
        for index in group:
            assignment[index] = best_split
        for index in group:
            filled[classes[index]][best_split] += 1

    moves = []
    new_rows = []
    for index, row in enumerate(rows):
        source = root / row["path"]
        name = Path(row["path"]).name
        target_dir = root / row["class"] / assignment[index]
        target = target_dir / name
        if target.exists() and target.resolve() != source.resolve():
            target = target_dir / f"{row['sha256'][:12]}_{name}"
        if target.resolve() != source.resolve():
            moves.append({
                "from": row["path"],
                "to": str(target.relative_to(root)).replace("\\", "/"),
                "class": row["class"],
                "oldSplit": row["split"],
                "newSplit": assignment[index],
            })
        updated = dict(row)
        updated["path"] = str(target.relative_to(root)).replace("\\", "/")
        updated["split"] = assignment[index]
        new_rows.append(updated)

    leak_groups = [group for group in groups.values()
                   if len({assignment[index] for index in group}) > 1]
    if leak_groups:
        raise SystemExit(f"{len(leak_groups)} groups still cross a split; refusing to write.")

    if not args.dry_run:
        for move in moves:
            source = root / move["from"]
            target = root / move["to"]
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.move(str(source), str(target))
        with (root / "manifest.csv").open("w", newline="", encoding="utf-8") as handle:
            writer = csv.DictWriter(handle, fieldnames=MANIFEST_FIELDS)
            writer.writeheader()
            for row in sorted(new_rows, key=lambda r: (r["class"], r["split"], r["path"])):
                writer.writerow({field: row.get(field, "") for field in MANIFEST_FIELDS})

    per_class = Counter(row["class"] for row in new_rows)
    per_split = Counter(row["split"] for row in new_rows)
    per_class_split = defaultdict(Counter)
    for row in new_rows:
        per_class_split[row["class"]][row["split"]] += 1

    report = {
        "dataset": str(root),
        "method": "embedding cosine >= threshold, connected groups",
        "similarity": args.similarity,
        "seed": args.seed,
        "dryRun": args.dry_run,
        "images": len(new_rows),
        "moved": len(moves),
        "movedByClass": dict(Counter(move["class"] for move in moves)),
        "groups": len(groups),
        "groupsWithMoreThanOneImage": sum(1 for g in groups.values() if len(g) > 1),
        "largestGroup": max(len(g) for g in groups.values()),
        "crossSplitGroupsAfter": len(leak_groups),
        "perClass": dict(per_class),
        "perSplit": {split: per_split.get(split, 0) for split in SPLITS},
        "perClassSplit": {code: {split: per_class_split[code].get(split, 0)
                                 for split in SPLITS}
                          for code in sorted(per_class_split)},
        "changes": moves,
    }
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, indent=2), encoding="utf-8")

    print(json.dumps({key: report[key] for key in
                      ("images", "moved", "groupsWithMoreThanOneImage",
                       "largestGroup", "perClass", "perSplit", "perClassSplit",
                       "dryRun")}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
