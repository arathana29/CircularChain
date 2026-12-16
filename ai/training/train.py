"""Train a MobileNetV3-Small classifier for CircularChain materials.

Only classes that are present in the prepared dataset are trained. The model
metadata records the supported classes, the dataset hash and the exact
configuration. No accuracy is written here; run evaluate.py for real numbers.

Two prepared layouts are supported:

    root/train/<CLASS>/...        (class first, as prepare_dataset.py writes)
    root/<CLASS>/train/...        (split first, as prepared/etid uses)

The split folders are never mixed: ImageFolder is not pointed at the dataset
root, because that would silently train on validation and test images.
"""

from __future__ import annotations

import argparse
import json
import platform
import random
import time
from pathlib import Path

import numpy as np
import torch
import torch.nn as nn
import torchvision
from PIL import Image
from torch.utils.data import DataLoader, Dataset
from torchvision import transforms

CLASSES = ("PCB", "CABLE", "BATTERY", "MOTOR", "ALUMINIUM", "PLASTIC")
IMAGENET_MEAN = (0.485, 0.456, 0.406)
IMAGENET_STD = (0.229, 0.224, 0.225)


def seed_everything(seed: int) -> None:
    random.seed(seed)
    np.random.seed(seed)
    torch.manual_seed(seed)
    torch.cuda.manual_seed_all(seed)
    torch.backends.cudnn.deterministic = True
    torch.backends.cudnn.benchmark = False
    torch.use_deterministic_algorithms(False)


def build_transforms() -> tuple[transforms.Compose, transforms.Compose]:
    train_tf = transforms.Compose([
        transforms.RandomResizedCrop(224, scale=(0.65, 1.0), ratio=(0.8, 1.25)),
        transforms.RandomHorizontalFlip(),
        transforms.RandomRotation(12),
        transforms.ColorJitter(brightness=0.25, contrast=0.25, saturation=0.2, hue=0.03),
        transforms.ToTensor(),
        transforms.Normalize(IMAGENET_MEAN, IMAGENET_STD),
        transforms.RandomErasing(p=0.15, scale=(0.02, 0.08)),
    ])
    eval_tf = transforms.Compose([
        transforms.Resize(256),
        transforms.CenterCrop(224),
        transforms.ToTensor(),
        transforms.Normalize(IMAGENET_MEAN, IMAGENET_STD),
    ])
    return train_tf, eval_tf


def _is_image(path: Path) -> bool:
    return path.is_file() and path.suffix.lower() in {".jpg", ".jpeg", ".png"}


class SplitDataset(Dataset):
    """One split of a prepared tree, with an explicit class order.

    The class order is fixed by the first split that is loaded (train), so the
    label index means the same class in every split. A class folder that is
    missing from a split is an error, not an empty class.
    """

    def __init__(self, root: Path, split: str, transform, classes: list[str] | None = None):
        self.root = root
        self.split = split
        self.transform = transform
        self.samples: list[tuple[Path, int]] = []

        class_first = (root / split).is_dir()
        if class_first:
            candidates = sorted(p.name for p in (root / split).iterdir() if p.is_dir())
        else:
            candidates = sorted(p.name for p in root.iterdir()
                                if p.is_dir() and p.name in CLASSES)
        if classes is not None:
            missing = [name for name in classes if name not in candidates]
            extra = [name for name in candidates if name not in classes]
            if missing or extra:
                raise SystemExit(
                    f"Split {split} does not match the training classes "
                    f"(missing={missing}, extra={extra}).")
            candidates = classes
        if not candidates:
            raise SystemExit(f"Split {split} has no class folders under {root}.")
        self.classes = candidates

        for label, name in enumerate(self.classes):
            folder = (root / split / name) if class_first else (root / name / split)
            if not folder.is_dir():
                raise SystemExit(f"Class {name} has no {split} folder under {root}.")
            files = sorted(p for p in folder.rglob("*") if _is_image(p))
            if not files:
                raise SystemExit(f"Class {name} has no images in {split}.")
            self.samples.extend((path, label) for path in files)

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, index: int):
        path, label = self.samples[index]
        with Image.open(path) as source:
            image = source.convert("RGB")
        if self.transform is not None:
            image = self.transform(image)
        return image, label


def macro_f1(y_true: list[int], y_pred: list[int], num_classes: int) -> float:
    """Unweighted mean F1 over every class, computed from a confusion matrix."""
    matrix = np.zeros((num_classes, num_classes), dtype=np.int64)
    for truth, predicted in zip(y_true, y_pred):
        matrix[truth, predicted] += 1
    scores = []
    for index in range(num_classes):
        tp = matrix[index, index]
        fp = matrix[:, index].sum() - tp
        fn = matrix[index, :].sum() - tp
        denominator = 2 * tp + fp + fn
        scores.append(0.0 if denominator == 0 else 2 * tp / denominator)
    return float(np.mean(scores))


def class_weights(dataset: SplitDataset) -> torch.Tensor:
    counts = np.bincount([label for _, label in dataset.samples],
                         minlength=len(dataset.classes)).astype(float)
    counts[counts == 0] = 1.0
    weights = counts.sum() / (len(counts) * counts)
    return torch.tensor(weights, dtype=torch.float32)


def run_epoch(model, loader, criterion, optimizer, device, train: bool):
    model.train(train)
    total_loss = 0.0
    correct = 0
    seen = 0
    y_true: list[int] = []
    y_pred: list[int] = []
    with torch.set_grad_enabled(train):
        for images, labels in loader:
            images, labels = images.to(device), labels.to(device)
            if train:
                optimizer.zero_grad(set_to_none=True)
            outputs = model(images)
            loss = criterion(outputs, labels)
            if train:
                loss.backward()
                optimizer.step()
            total_loss += loss.item() * images.size(0)
            predicted = outputs.argmax(1)
            correct += (predicted == labels).sum().item()
            seen += images.size(0)
            y_true.extend(labels.tolist())
            y_pred.extend(predicted.tolist())
    classes = len(loader.dataset.classes)
    return (total_loss / max(seen, 1), correct / max(seen, 1),
            macro_f1(y_true, y_pred, classes))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--epochs", type=int, default=20)
    parser.add_argument("--batch-size", type=int, default=32)
    parser.add_argument("--lr", type=float, default=3e-4)
    parser.add_argument("--weight-decay", type=float, default=1e-4)
    parser.add_argument("--seed", type=int, default=1337)
    parser.add_argument("--workers", type=int, default=0)
    parser.add_argument("--patience", type=int, default=6,
                        help="stop after this many epochs without a better validation macro F1")
    parser.add_argument("--no-pretrained", action="store_true",
                        help="train from random weights; not a real capability claim")
    parser.add_argument("--dataset-report", type=Path, default=None)
    args = parser.parse_args()

    seed_everything(args.seed)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")

    train_tf, eval_tf = build_transforms()
    train_ds = SplitDataset(args.data, "train", train_tf)
    val_ds = SplitDataset(args.data, "val", eval_tf, classes=train_ds.classes)
    test_ds = SplitDataset(args.data, "test", eval_tf, classes=train_ds.classes)

    if len(train_ds.classes) < 2:
        raise SystemExit("Need at least two classes with images to train.")
    classes = list(train_ds.classes)
    unsupported = [code for code in CLASSES if code not in classes]

    weights = torchvision.models.MobileNet_V3_Small_Weights.IMAGENET1K_V1
    model = torchvision.models.mobilenet_v3_small(
        weights=None if args.no_pretrained else weights)
    in_features = model.classifier[-1].in_features
    model.classifier[-1] = nn.Linear(in_features, len(classes))
    model.to(device)

    criterion = nn.CrossEntropyLoss(weight=class_weights(train_ds).to(device))
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr,
                                  weight_decay=args.weight_decay)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=args.epochs)

    generator = torch.Generator()
    generator.manual_seed(args.seed)
    train_loader = DataLoader(train_ds, batch_size=args.batch_size, shuffle=True,
                              num_workers=args.workers, generator=generator)
    val_loader = DataLoader(val_ds, batch_size=args.batch_size, shuffle=False,
                            num_workers=args.workers)

    best_f1 = -1.0
    best_epoch = 0
    best_state = None
    history = []
    started = time.time()
    stale = 0
    for epoch in range(1, args.epochs + 1):
        train_loss, train_acc, train_f1 = run_epoch(
            model, train_loader, criterion, optimizer, device, True)
        val_loss, val_acc, val_f1 = run_epoch(
            model, val_loader, criterion, optimizer, device, False)
        scheduler.step()
        history.append({"epoch": epoch, "trainLoss": train_loss, "trainAcc": train_acc,
                        "trainMacroF1": train_f1, "valLoss": val_loss,
                        "valAcc": val_acc, "valMacroF1": val_f1,
                        "lr": optimizer.param_groups[0]["lr"]})
        print(f"epoch {epoch}: train loss {train_loss:.4f} acc {train_acc:.4f} "
              f"f1 {train_f1:.4f} | val loss {val_loss:.4f} acc {val_acc:.4f} "
              f"f1 {val_f1:.4f}", flush=True)
        if val_f1 > best_f1:
            best_f1 = val_f1
            best_epoch = epoch
            stale = 0
            best_state = {key: value.detach().cpu().clone()
                          for key, value in model.state_dict().items()}
        else:
            stale += 1
            if args.patience > 0 and stale >= args.patience:
                print(f"early stop: no better validation macro F1 for {stale} epochs",
                      flush=True)
                break

    args.output.mkdir(parents=True, exist_ok=True)
    if best_state is not None:
        model.load_state_dict(best_state)
    torch.save(model.state_dict(), args.output / "model.pt")

    dataset_hash = ""
    class_counts = {}
    if args.dataset_report and args.dataset_report.exists():
        report = json.loads(args.dataset_report.read_text(encoding="utf-8"))
        dataset_hash = report.get("dataset_hash", "")
        class_counts = report.get("per_class") or report.get("perClass", {})

    metadata = {
        "modelName": "mobilenet_v3_small",
        "modelVersion": args.output.name,
        "architecture": "torchvision.models.mobilenet_v3_small",
        "pretrainedWeights": "IMAGENET1K_V1" if not args.no_pretrained else "none",
        "numClasses": len(classes),
        "labels": classes,
        "supportedClasses": classes,
        "unsupportedClasses": unsupported,
        "inputSize": 224,
        "normalisation": {"mean": IMAGENET_MEAN, "std": IMAGENET_STD},
        "training": {
            "epochs": args.epochs,
            "epochsRun": len(history),
            "batchSize": args.batch_size,
            "learningRate": args.lr,
            "weightDecay": args.weight_decay,
            "optimizer": "AdamW",
            "scheduler": "CosineAnnealingLR",
            "loss": "CrossEntropyLoss with inverse-frequency class weights",
            "augmentation": ["RandomResizedCrop(224, 0.65-1.0)",
                             "RandomHorizontalFlip", "RandomRotation(12)",
                             "ColorJitter", "RandomErasing(p=0.15)"],
            "pretrained": not args.no_pretrained,
            "seed": args.seed,
            "modelSelection": "best validation macro F1 (test split never loaded for selection)",
            "earlyStoppingPatience": args.patience,
        },
        "dataset": {
            "root": str(args.data.resolve()),
            "hash": dataset_hash,
            "classCounts": class_counts,
            "perSplit": {
                "train": dict(zip(classes, np.bincount(
                    [label for _, label in train_ds.samples], minlength=len(classes)).tolist())),
                "val": dict(zip(classes, np.bincount(
                    [label for _, label in val_ds.samples], minlength=len(classes)).tolist())),
                "test": dict(zip(classes, np.bincount(
                    [label for _, label in test_ds.samples], minlength=len(classes)).tolist())),
            },
        },
        "environment": {
            "python": platform.python_version(),
            "torch": torch.__version__,
            "torchvision": torchvision.__version__,
            "cuda": torch.version.cuda,
            "device": str(device),
        },
        "bestValidationMacroF1": best_f1,
        "bestEpoch": best_epoch,
        "history": history,
        "trainedAt": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "durationSeconds": round(time.time() - started, 1),
        "notes": [
            "bestValidationMacroF1 is measured on the validation split, not the test split.",
            "Run evaluate.py for test metrics and a confusion matrix.",
            "The model supports only the classes in labels. Others are unsupported.",
        ],
    }
    (args.output / "metadata.json").write_text(json.dumps(metadata, indent=2),
                                                encoding="utf-8")
    print(f"saved {args.output / 'model.pt'}")
    print(f"classes: {classes}")
    if unsupported:
        print(f"NOT supported: {unsupported}. The service will not predict them.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
