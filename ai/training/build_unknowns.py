"""Build an unknown-material evaluation set from ETID classes the model never saw.

The prepared dataset contains only Battery, Cable and PCB. ETID also has
Keyboard, Laptop, Mobile and Mouse folders. Those images are outside the three
supported classes, were never used for training, and are not ETID test images.
They are therefore valid unknown-material examples for this task.

The script does not copy the source images. It records their path, SHA-256 and
provenance in a manifest. It also writes a small stress set (blurred, dark and
low-resolution copies) and a set of synthetic probes. Derived images are written
to the output folder; originals stay untouched.

Development and final unknown sets are assigned by SHA-256 so a rerun gives the
same split and exact duplicates stay in one set. No threshold is chosen here.

Run:
    python build_unknowns.py \
        --etid "C:/.../ETID/extracted/E-Tadweer Image Dataset (ETID)" \
        --out "C:/.../unknown-eval"
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import random
from collections import Counter, defaultdict
from pathlib import Path

from PIL import Image, ImageEnhance, ImageFilter

UNKNOWN_CLASSES = ("Keyboard", "Laptop", "Mobile", "Mouse")
SUPPORTED_CLASSES = ("Battery", "Cable", "PCB")
DERIVED_PER_CATEGORY_PER_SPLIT = 12
SYNTHETIC_PROBES = 16
SOURCE_URL = "https://data.mendeley.com/datasets/bndsgcspbx/1"
LICENCE = "CC BY 4.0 (ETID; third-party content caveat unresolved)"


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def image_info(path: Path) -> tuple[int, int, str] | None:
    try:
        with Image.open(path) as image:
            image.verify()
        with Image.open(path) as image:
            image.load()
            return image.width, image.height, (image.format or "").upper()
    except Exception:
        return None


def split_for(digest: str) -> str:
    return "dev" if int(digest[:8], 16) % 2 == 0 else "final"


def select_originals(root: Path, prepared_shas: set[str]) -> list[dict]:
    rows: list[dict] = []
    by_sha: dict[str, list[dict]] = defaultdict(list)
    skipped_small = 0
    skipped_duplicate_of_prepared = 0
    for name in UNKNOWN_CLASSES:
        folder = root / name
        if not folder.is_dir():
            raise SystemExit(f"missing ETID class folder: {folder}")
        for path in sorted(folder.iterdir()):
            if not path.is_file():
                continue
            info = image_info(path)
            if info is None:
                continue
            width, height, fmt = info
            if min(width, height) < 96:
                skipped_small += 1
                continue
            digest = sha256_file(path)
            if digest in prepared_shas:
                skipped_duplicate_of_prepared += 1
                continue
            row = {
                "path": str(path),
                "label": name.upper(),
                "category": name.lower(),
                "split": split_for(digest),
                "source": "ETID (E-Tadweer Image Dataset)",
                "sourceUrl": SOURCE_URL,
                "license": LICENCE,
                "condition": "original",
                "transform": "none",
                "derivedFrom": "",
                "sha256": digest,
                "width": width,
                "height": height,
                "format": fmt,
            }
            rows.append(row)
            by_sha[digest].append(row)

    # Exact duplicates must not land in both dev and final.
    for digest, group in by_sha.items():
        if len(group) > 1:
            split = split_for(digest)
            for row in group:
                row["split"] = split
    print(f"originals={len(rows)} small_skipped={skipped_small} "
          f"duplicate_of_prepared_skipped={skipped_duplicate_of_prepared}")
    return rows


def write_derived(out_dir: Path, originals: list[dict]) -> list[dict]:
    rows: list[dict] = []
    by_category_split: dict[tuple[str, str], list[dict]] = defaultdict(list)
    for row in originals:
        by_category_split[(row["category"], row["split"])].append(row)

    rng = random.Random(20261211)
    for (category, split), group in sorted(by_category_split.items()):
        chosen = sorted(group, key=lambda item: item["sha256"])[:DERIVED_PER_CATEGORY_PER_SPLIT]
        if not chosen:
            continue
        chosen = rng.sample(chosen, min(len(chosen), DERIVED_PER_CATEGORY_PER_SPLIT))
        for index, source in enumerate(chosen):
            with Image.open(source["path"]) as image:
                base = image.convert("RGB")
            variants = {
                "blurred": base.resize((max(96, base.width // 2), max(96, base.height // 2)))
                              .filter(ImageFilter.GaussianBlur(radius=3.5)),
                "dark": ImageEnhance.Brightness(base.resize((320, 320)))
                            .enhance(0.30),
                "low_resolution": base.resize((96, 96)).resize((320, 320)),
            }
            for condition, image in variants.items():
                folder = out_dir / "derived" / condition
                folder.mkdir(parents=True, exist_ok=True)
                target = folder / f"{category}_{index:03d}_{source['sha256'][:10]}.jpg"
                image.save(target, format="JPEG", quality=75)
                rows.append({
                    "path": str(target),
                    "label": source["label"],
                    "category": category,
                    "split": split,
                    "source": "ETID original, transformed by ai/training/build_unknowns.py",
                    "sourceUrl": SOURCE_URL,
                    "license": LICENCE,
                    "condition": condition,
                    "transform": f"{condition} copy of {source['path']}",
                    "derivedFrom": source["path"],
                    "sha256": sha256_file(target),
                    "width": image.width,
                    "height": image.height,
                    "format": "JPEG",
                })
    print(f"derived={len(rows)}")
    return rows


def write_synthetics(out_dir: Path) -> list[dict]:
    rows: list[dict] = []
    folder = out_dir / "probes"
    folder.mkdir(parents=True, exist_ok=True)
    rng = random.Random(424242)
    specs = [("white", (255, 255, 255)), ("black", (0, 0, 0)),
             ("grey", (128, 128, 128)), ("green", (40, 120, 60))]
    for name, colour in specs:
        image = Image.new("RGB", (224, 224), colour)
        target = folder / f"synthetic_{name}.png"
        image.save(target, format="PNG")
        rows.append({
            "path": str(target), "label": "NONE", "category": "synthetic",
            "split": "probes", "source": "generated by build_unknowns.py",
            "sourceUrl": "", "license": "generated, no rights issue",
            "condition": "synthetic", "transform": "uniform colour",
            "derivedFrom": "", "sha256": sha256_file(target),
            "width": 224, "height": 224, "format": "PNG",
        })
    for index in range(SYNTHETIC_PROBES):
        image = Image.new("RGB", (224, 224))
        pixels = [rng.randrange(256) for _ in range(224 * 224 * 3)]
        image.putdata([tuple(pixels[i:i + 3]) for i in range(0, len(pixels), 3)])
        target = folder / f"synthetic_noise_{index:02d}.png"
        image.save(target, format="PNG")
        rows.append({
            "path": str(target), "label": "NONE", "category": "synthetic_noise",
            "split": "probes", "source": "generated by build_unknowns.py",
            "sourceUrl": "", "license": "generated, no rights issue",
            "condition": "synthetic", "transform": "uniform random RGB noise",
            "derivedFrom": "", "sha256": sha256_file(target),
            "width": 224, "height": 224, "format": "PNG",
        })
    print(f"probes={len(rows)}")
    return rows


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--etid", required=True, type=Path,
                        help="ETID 'E-Tadweer Image Dataset (ETID)' folder")
    parser.add_argument("--prepared", required=True, type=Path,
                        help="prepared/etid folder with manifest.csv")
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()

    prepared_shas = {row["sha256"] for row in csv.DictReader(
        (args.prepared / "manifest.csv").open(newline="", encoding="utf-8"))}
    args.out.mkdir(parents=True, exist_ok=True)

    originals = select_originals(args.etid.resolve(), prepared_shas)
    derived = write_derived(args.out.resolve(), originals)
    probes = write_synthetics(args.out.resolve())
    rows = originals + derived + probes

    columns = ["path", "label", "category", "split", "condition", "transform",
               "source", "sourceUrl", "license", "derivedFrom", "sha256",
               "width", "height", "format"]
    with (args.out / "manifest.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.DictWriter(handle, fieldnames=columns)
        writer.writeheader()
        writer.writerows(rows)

    originals_only = [row for row in originals]
    summary = {
        "created": "2026-12-11",
        "source": "ETID classes not in the prepared dataset",
        "sourceUrl": SOURCE_URL,
        "license": LICENCE,
        "supportedClassesNeverUsedAsUnknowns": list(SUPPORTED_CLASSES),
        "manifest": str(args.out / "manifest.csv"),
        "counts": {
            "original": len(originals_only),
            "derived": len(derived),
            "probes": len(probes),
            "total": len(rows),
        },
        "originalsPerCategory": dict(Counter(row["category"] for row in originals_only)),
        "originalsPerSplit": dict(Counter(row["split"] for row in originals_only)),
        "derivedPerCondition": dict(Counter(row["condition"] for row in derived)),
        "notes": [
            "Originals are referenced in place; only derived stress copies are written here.",
            "Dev/final assignment uses SHA-256, so it is deterministic and exact duplicates stay together.",
            "Near-duplicate images may still cross dev/final; this is a known limitation.",
            "Synthetic probes are not materials and are reported separately.",
        ],
    }
    (args.out / "summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps(summary, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
