# Mixed-label near-duplicate groups: human review

Date prepared: 11 December 2026.
Review status: **UNRESOLVED. No human decision has been recorded.**
Reviewer: not assigned. Review date: not set.

The embedding audit (cosine >= 0.97) found three connected groups that contain
both BATTERY and PCB labels. The images were **not** relabelled, moved or
deleted. Each group needs a human decision.

Contact sheet: `mixed-groups.png` (groups G1 to G3).
Machine-readable record to fill in: `review-record.csv` (12 rows, one per
image).

Origin for every image below: ETID v1 class folder, CC BY 4.0 with the
dataset's third-party-content caveat. All groups are wholly inside one split,
so they do not leak across train/validation/test.

## Review record fields

| Field | Meaning |
| --- | --- |
| `decision` | One of `labels_ok`, `relabel`, `multi_object`, `exclude` |
| `corrected_label` | BATTERY or PCB when `decision = relabel`; blank otherwise |
| `reviewer_role` | Role only, for example `material engineer`; no personal name in Git |
| `review_date` | ISO date, for example 2026-12-20 |
| `explanation` | One or two sentences: what the photo shows and why |

Do not write a decision that was not made. A blank row means "still
unresolved".

## Group 1

- Labels in group: BATTERY, PCB
- Split: train
- Visual observation (not a decision): Both photos show a memory module (a
  PCB-type object). The BATTERY label is doubtful.

| # | Path | Label | SHA-256 | Origin |
| --- | --- | --- | --- | --- |
| 1 | `BATTERY/train/Ewaste-6_battery_138.jpg` | BATTERY | `9056f662857ce4f1…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class Battery |
| 2 | `PCB/train/Ewaste-6_pcb_495.jpg` | PCB | `381cc6e6ccf1a934…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class PCB |

Decision: **unresolved.**

- [ ] Both labels are correct; the objects look alike.
- [ ] One or more images are mislabelled; state the corrected label.
- [ ] The photo contains more than one object; state which one is the subject.
- [ ] Exclude the group from future training; record the reason.

Reviewer role: __________  Review date: __________  Explanation: __________

## Group 2

- Labels in group: BATTERY, PCB
- Split: train
- Visual observation (not a decision): Eight near-identical photos of a ceiling
  fixture. Both labels appear in one photo series; at least one label is wrong.

| # | Path | Label | SHA-256 | Origin |
| --- | --- | --- | --- | --- |
| 1 | `BATTERY/train/image_20260217_165907.jpg` | BATTERY | `ca456a6eae71efa2…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class Battery |
| 2 | `PCB/train/image_20260217_171402.jpg` | PCB | `442029a76bc1dadf…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class PCB |
| 3 | `PCB/train/image_20260217_171341.jpg` | PCB | `ffbceb7e0b5f5130…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class PCB |
| 4 | `BATTERY/train/image_20260217_170209.jpg` | BATTERY | `cc50dddd5de60365…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class Battery |
| 5 | `BATTERY/train/image_20260217_170129.jpg` | BATTERY | `fd2fd7512d9bf359…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class Battery |
| 6 | `PCB/train/image_20260217_171422.jpg` | PCB | `3e5cf4f5ae9db9ee…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class PCB |
| 7 | `BATTERY/train/image_20260217_170109.jpg` | BATTERY | `ab764a0471ffcffb…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class Battery |
| 8 | `BATTERY/train/image_20260217_170028.jpg` | BATTERY | `535da0afdb7e0f37…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class Battery |

Decision: **unresolved.**

- [ ] Both labels are correct; the objects look alike.
- [ ] One or more images are mislabelled; state the corrected label.
- [ ] The photo contains more than one object; state which one is the subject.
- [ ] Exclude the group from future training; record the reason.

Reviewer role: __________  Review date: __________  Explanation: __________

## Group 3

- Labels in group: BATTERY, PCB
- Split: val
- Visual observation (not a decision): One pile of mixed e-waste on a green
  conveyor. The photo contains several materials, so one label cannot describe
  it.

| # | Path | Label | SHA-256 | Origin |
| --- | --- | --- | --- | --- |
| 1 | `BATTERY/val/Ewaste-12_battery_27.jpg` | BATTERY | `348ed49977e01892…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class Battery |
| 2 | `PCB/val/Ewaste-12_pcb_4.jpg` | PCB | `7e75bb8de500d609…` | ETID v1 (Mendeley 10.17632/bndsgcspbx.1) class PCB |

Decision: **unresolved.**

- [ ] Both labels are correct; the objects look alike.
- [ ] One or more images are mislabelled; state the corrected label.
- [ ] The photo contains more than one object; state which one is the subject.
- [ ] Exclude the group from future training; record the reason.

Reviewer role: __________  Review date: __________  Explanation: __________

## Summary

| Group | Images | Split | Decision | Reviewer role | Review date |
| --- | --- | --- | --- | --- | --- |
| G1 | 2 | train | Unresolved | — | — |
| G2 | 8 | train | Unresolved | — | — |
| G3 | 2 | val | Unresolved | — | — |

No automatic label change was made. These groups stay in the dataset and are
reported as a known limitation of the evaluation.

## How to complete this review

1. Open `mixed-groups.png` and the 12 image paths above.
2. Decide each group with the options given. If the photo shows a pile, say
   which object was meant to be the subject, or mark it `multi_object`.
3. Fill `review-record.csv`, then copy the decision into this file and update
   the summary table.
4. Do not delete images. If a group is excluded, record that and note it in the
   dataset report; removal needs its own written decision.
5. Re-run the dataset audit only after the record is filled.
