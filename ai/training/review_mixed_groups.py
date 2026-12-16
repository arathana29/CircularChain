"""Write a human-review sheet for cross-class near-duplicate groups.

Reads the embedding audit report, takes every group whose images have more than
one class label, and writes:

  * a numbered contact sheet for human inspection,
  * a Markdown review report with per-image paths, labels, hashes and origin,
  * one empty "decision" line per group.

It never relabels, moves or deletes an image.

Run:
    python review_mixed_groups.py \
        --audit <reports>/etid_audit.json \
        --data <prepared>/etid \
        --out <repo>/ai/docs/review/mixed-groups.md \
        --sheet <repo>/ai/docs/review/mixed-groups.png
"""

from __future__ import annotations

import argparse
import csv
import json
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

TILE = 320
PADDING = 8
HEADER = 34

# Visual notes from a manual look at the contact sheet. These are observations
# for the reviewer, not label changes.
OBSERVATIONS = {
    1: "Both photos show a memory module (a PCB-type object). The BATTERY label is doubtful.",
    2: "Eight near-identical photos of a ceiling fixture. Both labels appear in one photo series; at least one label is wrong.",
    3: "One pile of mixed e-waste on a green conveyor. The photo contains several materials, so one label cannot describe it.",
}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--audit", required=True, type=Path)
    parser.add_argument("--data", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--sheet", required=True, type=Path)
    args = parser.parse_args()

    audit = json.loads(args.audit.read_text(encoding="utf-8"))
    groups = audit["nearDuplicate"]["embedding"]["crossClassExamples"]
    manifest = {row["path"]: row for row in csv.DictReader(
        (args.data / "manifest.csv").open(newline="", encoding="utf-8"))}

    flat = [(index, path) for index, group in enumerate(groups, start=1)
            for path in group["images"]]
    columns = 4
    rows = (len(flat) + columns - 1) // columns
    cell_height = TILE + HEADER
    sheet = Image.new("RGB", (columns * (TILE + PADDING) + PADDING,
                              rows * (cell_height + PADDING) + PADDING),
                      (245, 245, 245))
    draw = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.truetype("arial.ttf", 16)
    except Exception:
        font = ImageFont.load_default()

    for position, (group_index, rel) in enumerate(flat):
        row, column = divmod(position, columns)
        x = PADDING + column * (TILE + PADDING)
        y = PADDING + row * (cell_height + PADDING)
        draw.rectangle([x, y, x + TILE, y + cell_height], fill=(255, 255, 255))
        label = f"G{group_index}  {manifest.get(rel, {}).get('class', '?')}"
        draw.text((x + 6, y + 8), label, fill=(20, 20, 20), font=font)
        with Image.open(args.data / rel) as image:
            thumbnail = image.convert("RGB")
            thumbnail.thumbnail((TILE, TILE))
        offset_x = x + (TILE - thumbnail.width) // 2
        offset_y = y + HEADER + (TILE - thumbnail.height) // 2
        sheet.paste(thumbnail, (offset_x, offset_y))

    args.sheet.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(args.sheet, format="PNG")

    lines = [
        "# Mixed-label near-duplicate groups: human review",
        "",
        "Date: 11 December 2026.",
        "",
        "The embedding audit (cosine >= 0.97) found three connected groups that",
        "contain both BATTERY and PCB labels. The images were **not** relabelled,",
        "moved or deleted. Each group needs a human decision.",
        "",
        f"Contact sheet: `{args.sheet.name}` (groups G1 to G{len(groups)}).",
        "",
        "Origin for every image below: ETID v1 class folder, CC BY 4.0 with the",
        "dataset's third-party-content caveat. All groups are wholly inside one",
        "split, so they do not leak across train/validation/test.",
        "",
    ]
    for index, group in enumerate(groups, start=1):
        lines.append(f"## Group {index}")
        lines.append("")
        lines.append(f"- Labels in group: {', '.join(group['classes'])}")
        lines.append(f"- Split: {', '.join(group['splits'])}")
        lines.append(f"- Visual observation (not a decision): {OBSERVATIONS.get(index, 'not recorded')}")
        lines.append("")
        lines.append("| # | Path | Label | SHA-256 | Origin |")
        lines.append("| --- | --- | --- | --- | --- |")
        for position, rel in enumerate(group["images"], start=1):
            row = manifest.get(rel, {})
            lines.append("| {} | `{}` | {} | `{}` | {} |".format(
                position, rel, row.get("class", "?"),
                row.get("sha256", "?")[:16] + "…", row.get("origin", "?")))
        lines.append("")
        lines.append("Decision (human): _unresolved. Choose one:_")
        lines.append("")
        lines.append("- [ ] Both labels are correct; the objects look alike.")
        lines.append("- [ ] One or more images are mislabelled; state the corrected label.")
        lines.append("- [ ] The photo contains more than one object; state which one is the subject.")
        lines.append("- [ ] Exclude the group from future training; record the reason.")
        lines.append("")
        lines.append("Reviewer: __________  Date: __________  Notes: __________")
        lines.append("")

    lines.extend([
        "## Status",
        "",
        "Unresolved. No automatic label change was made. These groups stay in the",
        "dataset and are reported as a known limitation of the evaluation.",
        "",
    ])
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text("\n".join(lines), encoding="utf-8")
    print(json.dumps({"groups": len(groups), "images": len(flat),
                      "report": str(args.out), "sheet": str(args.sheet)}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
