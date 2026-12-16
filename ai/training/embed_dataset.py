"""Compute ImageNet MobileNetV3-Small embeddings for near-duplicate checks.

Only used as an analysis aid: an embedding is not a label and never becomes
training data. Writes an .npz with paths and float32 vectors.
"""

from __future__ import annotations

import argparse
import csv
from pathlib import Path

import numpy as np
import torch
import torchvision
from PIL import Image
from torchvision import transforms

IMAGENET_MEAN = (0.485, 0.456, 0.406)
IMAGENET_STD = (0.229, 0.224, 0.225)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--batch-size", type=int, default=64)
    args = parser.parse_args()

    root = args.data.resolve()
    rows = list(csv.DictReader((root / "manifest.csv").open(newline="", encoding="utf-8")))
    transform = transforms.Compose([
        transforms.Resize(256),
        transforms.CenterCrop(224),
        transforms.ToTensor(),
        transforms.Normalize(IMAGENET_MEAN, IMAGENET_STD),
    ])

    weights = torchvision.models.MobileNet_V3_Small_Weights.IMAGENET1K_V1
    model = torchvision.models.mobilenet_v3_small(weights=weights)
    model.classifier = torch.nn.Identity()
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    model.to(device).eval()

    vectors = []
    paths = [row["path"] for row in rows]
    shas = [row["sha256"] for row in rows]
    with torch.no_grad():
        for start in range(0, len(paths), args.batch_size):
            batch = []
            for rel in paths[start:start + args.batch_size]:
                with Image.open(root / rel) as source:
                    batch.append(transform(source.convert("RGB")))
            inputs = torch.stack(batch).to(device)
            vectors.append(model(inputs).cpu().numpy())
            if start % 640 == 0:
                print(f"{start + len(batch)}/{len(paths)}", flush=True)

    matrix = np.concatenate(vectors).astype(np.float32)
    matrix /= np.linalg.norm(matrix, axis=1, keepdims=True)
    np.savez_compressed(args.out, paths=np.array(paths),
                        sha256=np.array(shas), vectors=matrix)
    print(f"wrote {args.out} {matrix.shape}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
