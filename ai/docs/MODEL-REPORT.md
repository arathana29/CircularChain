# Model report

Date: 11 December 2026 (training and evaluation pass).

Every number in this report was produced by a command in this workspace. The
test split was opened once, after training and model selection were finished.

## Status

| Item | Value |
| --- | --- |
| Architecture | MobileNetV3-Small (torchvision), ImageNet `IMAGENET1K_V1` weights |
| Input | 224 x 224 RGB, ImageNet mean/std |
| Output | Softmax over 3 classes: BATTERY, CABLE, PCB |
| Model version | `etid-v1` |
| Weights | `ai/inference-service/models/model.pt` (not committed) |
| Weights SHA-256 | `f58a0cac509b3718b80dd3b221c54788a2a58d4813e21a03a8f0c543ec17f464` |
| Metadata SHA-256 | `31d12645d8e33588dc1266b2007c0f729f586d7722984abb7b9cfadc12b12183` |
| Rejection reference | `reference_embeddings.npz`, SHA-256 `966df14bb783adc696a78274189526b4cf02978ab42b2304c55936f4a864431d` |
| File size | 6,206,618 bytes |
| Trained | 2026-12-11T06:14:21Z, 1,487.6 s on a GTX 1650 |
| Test accuracy | 0.9953 (422 / 424 correct) |
| Test macro F1 | 0.9966 |
| Baseline macro F1 | 0.2257 |
| Unknown rejection | kNN embedding rule, partial (84.9% on ETID unknowns); threshold 0.745773 kept after dev comparison |
| Commercial clearance | **Not established**. See Licence. |
| Production readiness | **Not production ready**. Experimental model. |

Runs and reports stay outside Git in `CircularChain-Datasets/`:

```
CircularChain-Datasets/
    runs/etid-v1/model.pt
    runs/etid-v1/metadata.json
    runs/etid-v1/evaluation/evaluation.json
    runs/etid-v1/evaluation/evaluation.md
    runs/train.log
    reports/etid_audit.json
    reports/etid_resplit.json
    reports/etid_embeddings.npz
```

## Dataset used

- ETID v1 (Mendeley, DOI 10.17632/bndsgcspbx.1, CC BY 4.0).
- Supported classes only: BATTERY 1,445, CABLE 183, PCB 1,201 (2,829 images).
- Bangladeshi E-Waste was **not** used.
- The split was rebuilt after the audit to keep every near-duplicate group in
  one split. See `DATASET-REPORT.md`.
- Post-fix dataset hash:
  `e8ad5d65f235dc66ad6c94c6128835fb5b720b74ef87b753eeb2891b72df3b29`.

| Class | Train | Val | Test | Total |
| --- | --- | --- | --- | --- |
| BATTERY | 1,011 | 217 | 217 | 1,445 |
| CABLE | 129 | 27 | 27 | 183 |
| PCB | 841 | 180 | 180 | 1,201 |
| **Total** | **1,981** | **424** | **424** | **2,829** |

## Training configuration

Captured in `metadata.json`:

- Optimiser AdamW, learning rate 3e-4, weight decay 1e-4, cosine annealing.
- 20 epochs, batch size 32, seed 1337, 4 data-loader workers.
- Loss: cross entropy with inverse-frequency class weights
  (BATTERY 0.653, CABLE 5.118, PCB 0.785 for the train counts).
- Augmentation: RandomResizedCrop(224, scale 0.65-1.0), horizontal flip,
  rotation 12 degrees, colour jitter, random erasing p=0.15.
- Model selection: best **validation macro F1**. The test split was not read
  during training or selection.
- Python 3.11.15, torch 2.5.1+cu121, torchvision 0.20.1+cu121, CUDA 12.1,
  device `cuda` (NVIDIA GeForce GTX 1650, 4 GB).

Class imbalance was handled with class weights, not with duplicated images.
No image was copied into validation or test, and augmentation was applied only
to training batches. Augmentation does not create new independent examples.

## Test metrics (untouched test split, 424 images)

| Class | Precision | Recall | F1 | Support |
| --- | --- | --- | --- | --- |
| BATTERY | 0.9909 | 1.0000 | 0.9954 | 217 |
| CABLE | 1.0000 | 1.0000 | 1.0000 | 27 |
| PCB | 1.0000 | 0.9889 | 0.9944 | 180 |
| Macro | 0.9970 | 0.9963 | 0.9966 | 424 |
| Weighted | 0.9953 | 0.9953 | 0.9953 | 424 |

Accuracy 0.9953. Test cross-entropy loss 0.0303.

Confusion matrix (rows actual, columns predicted):

| | BATTERY | CABLE | PCB |
| --- | --- | --- | --- |
| BATTERY | 217 | 0 | 0 |
| CABLE | 0 | 27 | 0 |
| PCB | 2 | 0 | 178 |

Majority-class baseline: BATTERY always, accuracy 0.5118, macro F1 0.2257.
The model beats the baseline on both measures.

## Overfitting evidence

- Train loss fell from 0.2621 to 0.0058; validation loss fell from 0.0685 to
  0.0283 and then stayed flat.
- Final train accuracy 0.9975 against final validation accuracy 0.9929.
- Best validation macro F1 was 0.9949 at epoch 15; the last five epochs gave no
  further improvement, so the gap is small but the model has memorised much of
  the training set.
- Test accuracy (0.9953) is close to validation, so the split is consistent.
  The very high score mostly shows that these three classes are visually easy in
  ETID, not that the model will work on CircularChain field photos.

## Reliability review (11 December 2026)

| Question | Finding |
| --- | --- |
| Train/validation loss gap | Final train loss 0.0058, validation loss 0.0283. Validation loss stopped improving after epoch 15. Some memorisation, no sign of a broken split. |
| Class imbalance | BATTERY 1,445 vs CABLE 183. Handled with class weights only (CABLE weight 5.118). No image was copied into val/test. |
| Cable support | 27 test images, precision and recall 1.0. The interval is wide; do not read this as a stable estimate for cable. |
| Per-class errors | Two PCB images predicted BATTERY (F1 0.9944). Nothing else was wrong. |
| Threshold selection | The softmax 0.55 gate was not tuned on test. The kNN gate was tuned on dev and opened the test/unknown-final sets once. |
| Decision order | kNN rejection first, then the softmax gate, then a label. Rejection returns no material code. |
| Calibration | Temperature 1.45 fitted on validation. It improved validation NLL and ECE and slightly worsened test ECE. The app shows no confidence percentage. |

## Real inference checks (11 December 2026)

The service was started with the trained checkpoint and called for real:

| Input | Result |
| --- | --- |
| PCB test JPEG | `OK PCB`, softmax 0.9999 |
| CABLE test PNG (converted) | `OK CABLE`, softmax 1.0 |
| BATTERY test JPEG | `OK BATTERY`, softmax 0.9992 |
| Plain white image | `UNCERTAIN`, top score 0.453 |
| Random-noise PNG | `OK PCB` 0.6368 |
| Heavily blurred keyboard photo | `OK BATTERY` 0.9850 |
| A Keyboard photo (unsupported class) | `OK PCB` 0.7230 |
| Text file named `.png` | HTTP 422 `INVALID_IMAGE` |
| Missing `model.pt` on a second instance | `/health` degraded, predict 503 `MODEL_NOT_LOADED` |

These checks were made **before** the rejection layer existed. They are the
reason it was added: random noise and a keyboard were both returned as
supported classes above the 0.55 threshold, and softmax is not an
out-of-distribution detector. The kNN rule above now rejects the same kind of
input; it was re-checked on 11 December 2026 (keyboard, mouse, mobile, noise,
white image and a blurred unknown image all returned `UNSUPPORTED_CATEGORY`,
no label). This is an improvement, not a guarantee: 15.1% of ETID unknowns
still pass.

## Unknown-material rejection (11 December 2026)

A closed-set model always returns one of its classes. A confidence threshold
was not enough: random noise scored PCB 0.6368 and a keyboard scored PCB 0.723.
Five rejection scores were compared on a dev split and then applied once to a
final split:

| Method | Dev AUROC | Final unknown rejection (known rejection about 2-3%) |
| --- | --- | --- |
| Maximum softmax | 0.9172 | 52.5% |
| Negative entropy | 0.9180 | 53.0% |
| Energy (logsumexp) | 0.9346 | 62.2% |
| Nearest class centroid | 0.8699 | 23.1% |
| k-nearest neighbour, k=5 | **0.9845** | **84.9%** |

Selected rule: mean cosine similarity of the 5 nearest training embeddings,
threshold 0.745773. The threshold was chosen on dev to keep known rejection at
about 2%; the final known rejection was 2.83%.

Final evaluation (424 ETID test images, 1,709 ETID unknown images):

| Metric | Value |
| --- | --- |
| Known accuracy without rejection | 0.9953 |
| Known accuracy after rejection | 0.9670 |
| Known rejection rate (FRR) | 0.0283 |
| Unknown rejection rate | 0.8490 |
| False acceptance rate (FAR) | 0.1510 |
| Accuracy on accepted known photos | 0.9951 |
| AUROC, known vs unknown | 0.9813 |

Per unknown category rejection: keyboard 72.4%, laptop 91.8%, mobile 92.5%,
mouse 81.6%. Keyboard is the weakest category. All 20 synthetic probes (white,
black, grey, green, random noise) were rejected.

The rejection result is **partial**. About 15% of ETID unknown images still
pass, and all of them are in-domain e-waste photos from the same collection.
No motor, aluminium, plastic or field photo was tested. Do not describe the
model as reliable on unknown material in the field.

## Rejection threshold comparison (11 December 2026)

A second analysis compared kNN thresholds on dev data only. The final unknown
set and the ETID test split were not read. Full file:
`CircularChain-Datasets/reports/threshold_analysis.json`.

| Point | Threshold | Known rejection | Unknown rejection | False acceptance | Human choices / 100 photos (unknown share 25%) |
| --- | --- | --- | --- | --- | --- |
| Lenient | 0.703576 | 1.18% | 57.89% | 42.11% | 11.4 |
| **Current** | **0.745773** | **2.12%** | **82.31%** | **17.69%** | **6.0** |
| Stricter | 0.758813 | 3.07% | 87.41% | 12.59% | 5.5 |
| Conservative | 0.793956 | 5.19% | 95.36% | 4.64% | 5.1 |
| Hard | 0.817117 | 10.14% | 97.74% | 2.26% | 8.2 |

Decision: **keep 0.745773**. It is the strictest point inside the 2%
known-rejection budget that was fixed before the final set was opened. The 3%
point is the first candidate for a field test: it almost halves dev false
acceptance, at the cost of about one more manual choice per 100 photos when
25% of photos are unknown. No default was changed.

## Calibration (11 December 2026)

Temperature scaling was fitted on validation data only (T = 1.45) and applied
unchanged to test:

| Set | Metric | Raw | Temperature scaled |
| --- | --- | --- | --- |
| Validation | NLL | 0.0285 | 0.0243 |
| Validation | ECE (15 bins) | 0.0079 | 0.0066 |
| Test | NLL | 0.0303 | 0.0271 |
| Test | ECE (15 bins) | 0.0062 | 0.0066 |

The raw softmax was already close to calibrated on this easy test set. The
temperature is reported for transparency and is not used to display a
confidence percentage in the app. Raw softmax is never called calibrated
confidence.

## Java integration

Verified through the running Spring Boot backend with `AI_ENABLED=true`:

- A real upload of a CABLE photo created a `SERVER_MODEL` row with
  `model_name=mobilenet_v3_small`, `model_version=etid-v1`, confidence 1.0 and
  an inference id; the lot screen reported `SUGGESTED CABLE`.
- Collector confirmation set the row to `ACCEPTED`.
- A collector correction to PCB added a `HUMAN_CORRECTION` / `CORRECTED` row and
  left the original model row unchanged. The human material stayed in charge.
- With the Python service stopped, lot creation still returned HTTP 201 and no
  prediction was stored. The app stayed usable.
- An invalid image returned `INVALID` through `/api/ai/classify`.

## Licence

- ETID is published under CC BY 4.0. Attribution to ETID and its contributors
  is required.
- The publisher states that further permission may be required for third-party
  content inside the dataset. That review has **not** been done for this
  training run or for the trained weights.
- This training is documented as an **experimental internal evaluation**. The
  model and its weights are not represented as commercially cleared.
- The ImageNet pretrained weights come from torchvision. Their licence is not a
  blocker for this use, but record it in any redistribution.
- Whether trained weights inherit restrictions from the dataset is a legal
  question and needs review before any commercial deployment.

## Reproduce

```bash
cd ai/training
python embed_dataset.py --data <prepared> --out <embeddings.npz>
python audit_dataset.py --data <prepared> --report <audit.json> \
    --embeddings <embeddings.npz>
python fix_split.py --data <prepared> --embeddings <embeddings.npz> \
    --report <resplit.json>                 # only when leakage is found
python train.py --data <prepared> --output <run> --dataset-report <audit.json>
python evaluate.py --run <run> --data <prepared> --out <run>/evaluation
```

## Browser workflow checks (11 December 2026)

Walked on the real React app with the Docker backend and the real `etid-v1`
service, at 390 x 844 and 768 x 1024.

| Check | Result |
| --- | --- |
| Collector registration and login | Works; new 6-digit PIN account created |
| Supported photo (PCB) | Suggestion shown: PCB, `etid-v1`, no percentage |
| Human confirmation | `SERVER_MODEL` row moved to `ACCEPTED`, reviewed_by set |
| Human correction PCB -> CABLE | Material becomes CABLE, original model row unchanged, `HUMAN_CORRECTION` row, journey note |
| Unsupported photo (keyboard) | "This photo may not show a material the model knows..." No label. Material summary `—` |
| Uncertain photo (mouse, softmax 0.544) | "Not enough confidence... choose the material yourself." No label, no percentage. Tamil message correct |
| Tamil UI | AI messages translated; **server-written journey notes and price explanations stay in English** |
| AI service stopped | Message "Material AI is not available..."; lot 6 still created (HTTP 201); no prediction row |
| Confidence percentages | None found on the screens checked |
| Layout | No horizontal overflow at 390 px or 768 px |
| Console | No JavaScript errors. The signed photo preview URL issued before a lot exists returns 403 |

Two gaps found and **not fixed** (out of this pass's scope):

- A photo preview URL created before the lot exists has no lot id, so
  `/api/media` returns 403 and the console shows a failed image request.
- When the inference service is unavailable, the backend writes a warning log
  but **no audit row**. Only an unsupported prediction writes an audit event.

## Limitations

- Only three classes are supported. MOTOR, ALUMINIUM and PLASTIC are
  unsupported and must be chosen by a human.
- Unknown input is partly rejected with a kNN rule. 15.1% of ETID unknown
  images still pass, and no motor, aluminium, plastic or field photo was tested.
- ETID photos were collected with a kiosk and public sources. Backgrounds are
  often repeated, so accuracy on CircularChain's own field photos is unknown.
- One photo is classified as a whole. Mixed or cluttered images are not
  segmented.
- Softmax scores are not calibrated confidence.
- Human confirmation remains the authority. The model only suggests.
