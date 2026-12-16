# Evaluation

## Method

1. Prepare the dataset once with `prepare_dataset.py`. Exact duplicates are
   removed before the split. Then run `embed_dataset.py` and
   `audit_dataset.py --embeddings ...` to check near duplicates, and
   `fix_split.py` when a near-duplicate group crosses a split. A score from a
   split with cross-split near duplicates is not trustworthy.
2. Train on `train/`, select the best epoch on `val/` (macro F1, not accuracy,
   because the classes are imbalanced).
3. Run `evaluate.py` once on `test/`. Do not tune on the test split.
4. Store `evaluation.json` and `evaluation.md` with the model version.

## Metrics

- Accuracy.
- Macro precision, recall and F1 (each class has equal weight).
- Weighted precision, recall and F1 (weighted by support).
- Per-class precision, recall, F1 and support.
- Confusion matrix with rows = actual and columns = predicted.

## Result for `etid-v1` (11 December 2026)

424 test images: accuracy 0.9953, macro precision/recall/F1
0.9970/0.9963/0.9966, test loss 0.0303. Baseline (always BATTERY) macro F1
0.2257. Cable, the smallest class (27 test images), had precision and recall
1.0. Two PCB images were predicted as BATTERY. Full files:
`CircularChain-Datasets/runs/etid-v1/evaluation/`.

## Reading the result

- Macro F1 shows whether a small class is being ignored.
- A high accuracy with a low macro F1 means the model mostly predicts the
  largest class.
- Look at the confusion matrix for a pair that is often swapped, for example
  CABLE and MOTOR.
- The service returns `UNCERTAIN` below the configured confidence threshold.
  Measure how often that happens on the test set before you change it.

## Unknown-material rejection (11 December 2026)

Method: compare five scores that say how close a photo is to the training data,
tune a threshold on the dev sets, then evaluate once on untouched final sets.
The dev sets are the validation split (424 known images) and 1,724 ETID unknown
images. The final sets are the test split (424 known images) and 1,709 ETID
unknown images (Keyboard, Laptop, Mobile, Mouse). Thresholds are chosen to keep
known rejection at or below 2% on dev.

Full method comparison (final, threshold fixed from dev):

| Score | AUROC | Known rejection | Unknown rejection | False acceptance |
| --- | --- | --- | --- | --- |
| Maximum softmax | 0.9145 | 3.07% | 52.5% | 47.5% |
| Negative entropy | 0.9155 | 3.07% | 53.0% | 47.1% |
| Energy | 0.9296 | 2.36% | 62.2% | 37.8% |
| Class centroid | 0.8570 | 2.83% | 23.1% | 76.9% |
| kNN (k=5) | **0.9813** | 2.83% | **84.9%** | 15.1% |

Selected score: kNN cosine similarity, threshold 0.745773.

- Known accuracy 0.9953 without rejection, 0.9670 after rejection.
- Accuracy on accepted known photos 0.9951.
- Unknown rejection per category: keyboard 72.4%, laptop 91.8%, mobile 92.5%,
  mouse 81.6%.
- Synthetic probes rejected: 20 of 20.

This is a trade-off, not a solution. About 15% of unknown e-waste photos still
receive a supported label. Report the false acceptance rate beside every claim.

Known limits: ETID unknown classes are visually close to the supported classes;
the dev/final split is not near-duplicate group-aware; no motor, aluminium,
plastic, mixed-waste or field photos were tested.

Files: `reports/rejection_evaluation.json`, `reports/rejection_features.npz`.

## Threshold operating points (dev data only)

`ai/training/threshold_analysis.py` compares kNN thresholds on the dev sets
only: the validation split (424 known images) and the unknown dev split (1,724
images). The ETID test split and the final unknown split were **not read**. The
run is stored at `CircularChain-Datasets/reports/threshold_analysis.json`.

Manual workload = photos per 100 that need a human material choice, for an
assumed unknown share: `(1 - share) * known rejection + share * false
acceptance`.

| Point | Threshold | Known accepted | Known rejected | Unknown rejected | Unknown false accept | Accepted-known accuracy | Human choices / 100 photos (unknown share 10% / 25% / 50%) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Lenient (1% dev) | 0.703576 | 98.82% | 1.18% | 57.89% | 42.11% | 0.9928 | 5.3 / 11.4 / 21.7 |
| **Current (2% dev)** | **0.745773** | **97.88%** | **2.12%** | **82.31%** | **17.69%** | **0.9928** | **3.7 / 6.0 / 9.9** |
| Stricter (3% dev) | 0.758813 | 96.93% | 3.07% | 87.41% | 12.59% | 0.9951 | 4.0 / 5.5 / 7.8 |
| Conservative (5% dev) | 0.793956 | 94.81% | 5.19% | 95.36% | 4.64% | 0.9950 | 5.1 / 5.1 / 4.9 |
| Hard (10% dev) | 0.817117 | 89.86% | 10.14% | 97.74% | 2.26% | 0.9948 | 9.4 / 8.2 / 6.2 |

How to read it:

- A stricter threshold raises unknown rejection and lowers false acceptance,
  but it also sends more fine photos to a person.
- The workload is not monotonic at high unknown shares, because a rejected
  unknown photo also needs a human. A stricter rule does not remove work; it
  moves the work from "fix a wrong suggestion" to "choose the material".
- The accuracy of photos that are still accepted does not improve much
  (0.9928 to 0.9951). The gain is in fewer wrong labels, not in a better
  classifier.

**Decision: keep 0.745773 as the production default.** No tested stricter point
stays inside the 2% known-rejection budget that was fixed before the final set
was opened, and field data does not exist to show which workload is acceptable.
The 3% point (0.758813) is the first candidate to test with field data: it cuts
dev false acceptance from 17.7% to 12.6% for about one more manual choice per
100 photos. Do not change the default without a field or new dev measurement.

## Calibration

Temperature scaling fitted on validation only: T = 1.45. Validation ECE (15
bins) 0.0079 raw to 0.0066 scaled; test ECE 0.0062 raw to 0.0066 scaled. Test
NLL 0.0303 raw to 0.0271 scaled. The raw scores were already close, so the app
shows no confidence percentage at all. Do not call raw softmax calibrated.

File: `reports/calibration.json`.

## Stored evaluation rows

`GET /api/admin/ai/evaluation?page=0&size=20` returns one row per stored server
prediction with the original label, confidence, model version, inference id,
status, the human-confirmed material, whether a human verified it, and both
timestamps. It returns no images and no personal data. It calculates no
accuracy.

## Field photos

No field photo exists. `evaluate_field.py` is ready and reports model version,
weights and reference checksums, both thresholds, coverage, outcome counts,
supported false rejection, unsupported false acceptance, a per-material table,
a confusion matrix and a per-condition table. It was tested on three non-field
images in a temporary folder only. See `FIELD-VALIDATION.md`.

## Production feedback

The `ai_prediction` table stores each server prediction with its model version,
confidence and inference id. A human correction is a new row with source
`HUMAN_CORRECTION` and status `CORRECTED`.

These records support evaluation:

- Correct prediction: a model row with status `ACCEPTED`.
- Human correction: a `HUMAN_CORRECTION` row after a model row.
- Uncertain: a `NEEDS_REVIEW` model row with no label.
- Unsupported category: an audit event `AI_UNSUPPORTED`.
- Failure: an audit event `AI_INFERENCE_FAILED` or `AI_INFERENCE_TIMEOUT`.

A human correction is not automatically a ground-truth label. The collector may
be wrong, and the correction may describe a mixed item. Use corrections as
evidence, not as unquestioned truth.

## Privacy

Do not export production photos for training by default. Any export needs a
documented purpose, consent or another lawful basis, retention limits and a
review. The evaluation can use the stored labels and confidence without copying
the images.
