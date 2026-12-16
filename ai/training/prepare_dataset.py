"""Prepare a licensed image dataset for CircularChain material classification.

Input layout:

    raw/
      PCB/          *.jpg *.jpeg *.png
      CABLE/
      BATTERY/
      MOTOR/
      ALUMINIUM/
      PLASTIC/

Optional provenance file (CSV) with columns:
    path,origin,license,consent_ref

The script:
  * rejects unsupported extensions and broken images,
  * rejects images below 224x224 and above 40 megapixels,
  * removes exact duplicates by SHA-256 before splitting (no leakage),
  * makes a stratified train/validation/test split,
  * copies images into a class/split tree,
  * writes manifest.csv and report.json.

It never downloads images and never invents labels.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import random
import shutil
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from typing import Dict, List

from PIL import Image, UnidentifiedImageError

CLASSES = ("PCB", "CABLE", "BATTERY", "MOTOR", "ALUMINIUM", "PLASTIC")
ALLOWED_EXT = {".jpg", ".jpeg", ".png"}
MIN_SIDE = 224
MAX_PIXELS = 40_000_000


@dataclass
class Item:
    source: Path
    class_code: str
    sha256: str
    width: int
    height: int
    fmt: str
    origin: str = ""
    license: str = ""
    consent_ref: str = ""
    split: str = ""
    dest: str = ""


@dataclass
class Report:
    classes: List[str] = field(default_factory=lambda: list(CLASSES))
    total_valid: int = 0
    duplicates_skipped: int = 0
    invalid_files: int = 0
    too_small: int = 0
    per_class: Dict[str, int] = field(default_factory=dict)
    per_split: Dict[str, Dict[str, int]] = field(default_factory=dict)
    invalid_examples: List[str] = field(default_factory=list)
    dataset_hash: str = ""
    notes: List[str] = field(default_factory=list)


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_provenance(path: Path | None) -> Dict[str, Dict[str, str]]:
    if not path or not path.exists():
        return {}
    rows: Dict[str, Dict[str, str]] = {}
    with path.open(newline="", encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            key = (row.get("path") or "").replace("\\", "/").strip()
            if key:
                rows[key] = {
                    "origin": row.get("origin", ""),
                    "license": row.get("license", ""),
                    "consent_ref": row.get("consent_ref", ""),
                }
    return rows


def inspect(path: Path) -> tuple[int, int, str] | None:
    try:
        with Image.open(path) as image:
            image.verify()
        with Image.open(path) as image:
            width, height = image.size
            fmt = (image.format or "").upper()
        if width <= 0 or height <= 0:
            return None
        if width < MIN_SIDE or height < MIN_SIDE:
            return None
        if width * height > MAX_PIXELS:
            return None
        return width, height, fmt
    except (UnidentifiedImageError, OSError, ValueError):
        return None


def split_counts(count: int, ratios: tuple[float, float, float]) -> tuple[int, int, int]:
    if count <= 0:
        return 0, 0, 0
    test = max(1, round(count * ratios[2])) if count >= 5 else 0
    val = max(1, round(count * ratios[1])) if count >= 5 else 0
    train = count - val - test
    if train < 1:
        return count, 0, 0
    return train, val, test


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--report", type=Path, default=None)
    parser.add_argument("--provenance", type=Path, default=None)
    parser.add_argument("--seed", type=int, default=1337)
    parser.add_argument("--train", type=float, default=0.70)
    parser.add_argument("--val", type=float, default=0.15)
    parser.add_argument("--test", type=float, default=0.15)
    parser.add_argument("--max-per-class", type=int, default=0,
                        help="0 keeps every valid image")
    args = parser.parse_args()

    if round(args.train + args.val + args.test, 6) != 1.0:
        raise SystemExit("train + val + test must equal 1.0")

    provenance = read_provenance(args.provenance)
    report = Report()

    seen_hashes: Dict[str, str] = {}
    per_class: Dict[str, List[Item]] = defaultdict(list)
    source_root = args.input.resolve()

    for class_code in CLASSES:
        class_dir = args.input / class_code
        if not class_dir.is_dir():
            report.notes.append(f"Class {class_code} has no folder.")
            continue
        for path in sorted(class_dir.rglob("*")):
            if not path.is_file() or path.suffix.lower() not in ALLOWED_EXT:
                continue
            info = inspect(path)
            if info is None:
                report.invalid_files += 1
                if len(report.invalid_examples) < 20:
                    report.invalid_examples.append(str(path.relative_to(source_root)))
                continue
            width, height, fmt = info
            digest = sha256_file(path)
            if digest in seen_hashes:
                report.duplicates_skipped += 1
                continue
            rel = str(path.relative_to(source_root)).replace("\\", "/")
            meta = provenance.get(rel, {})
            item = Item(path, class_code, digest, width, height, fmt,
                        meta.get("origin", ""), meta.get("license", ""),
                        meta.get("consent_ref", ""))
            seen_hashes[digest] = class_code
            per_class[class_code].append(item)

    if args.max_per_class > 0:
        rng = random.Random(args.seed)
        for code, items in per_class.items():
            if len(items) > args.max_per_class:
                rng.shuffle(items)
                report.notes.append(
                    f"{code}: capped from {len(items)} to {args.max_per_class} images.")
                per_class[code] = items[:args.max_per_class]

    rng = random.Random(args.seed)
    split_items: Dict[str, List[Item]] = {"train": [], "val": [], "test": []}

    for class_code, items in per_class.items():
        rng.shuffle(items)
        n_train, n_val, n_test = split_counts(len(items), (args.train, args.val, args.test))
        for index, item in enumerate(items):
            if index < n_train:
                item.split = "train"
            elif index < n_train + n_val:
                item.split = "val"
            else:
                item.split = "test"
            split_items[item.split].append(item)

    if args.output.exists():
        shutil.rmtree(args.output)
    manifest_rows: List[Item] = []
    for split, items in split_items.items():
        for item in items:
            target_dir = args.output / item.class_code / split
            target_dir.mkdir(parents=True, exist_ok=True)
            target = target_dir / item.source.name
            if target.exists():
                target = target_dir / f"{item.sha256[:12]}_{item.source.name}"
            shutil.copy2(item.source, target)
            item.dest = str(target.relative_to(args.output)).replace("\\", "/")
            manifest_rows.append(item)

    report.total_valid = len(manifest_rows)
    report.per_class = dict(Counter(item.class_code for item in manifest_rows))
    for split, items in split_items.items():
        report.per_split[split] = dict(Counter(item.class_code for item in items))

    manifest = args.output / "manifest.csv"
    with manifest.open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["path", "sha256", "class", "split", "width", "height",
                         "format", "origin", "license", "consent_ref"])
        for item in sorted(manifest_rows, key=lambda row: (row.class_code, row.split, row.dest)):
            writer.writerow([item.dest, item.sha256, item.class_code, item.split,
                             item.width, item.height, item.fmt, item.origin,
                             item.license, item.consent_ref])

    hash_seed = "|".join(sorted(f"{item.sha256}:{item.split}" for item in manifest_rows))
    report.dataset_hash = hashlib.sha256(hash_seed.encode("utf-8")).hexdigest()

    report_path = args.report or (args.output / "report.json")
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(report.__dict__, indent=2), encoding="utf-8")

    print(json.dumps({
        "total_valid": report.total_valid,
        "per_class": report.per_class,
        "per_split": report.per_split,
        "dataset_hash": report.dataset_hash,
        "report": str(report_path),
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
