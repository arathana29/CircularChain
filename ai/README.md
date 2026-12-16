# CircularChain AI

This folder contains the material-intelligence part of CircularChain:

- `training/` - reproducible dataset preparation, training and evaluation.
- `inference-service/` - a small CPU inference API used by the Java backend.
- `docs/` - dataset report, model report, API contract and evaluation method.

## Tests

```bash
cd ai/inference-service
python -m pytest -q       # 12 tests, uses a fake predictor, no weights needed
```

`pytest.ini` puts the service root on `sys.path`.

## Honest status

A real model was trained and evaluated on 11 December 2026: MobileNetV3-Small,
version `etid-v1`, three classes (BATTERY, CABLE, PCB), test accuracy 0.9953 and
macro F1 0.9966 on 424 untouched ETID test images. See `docs/MODEL-REPORT.md`.

- `model.pt`, `metadata.json` and `reference_embeddings.npz` are in
  `ai/inference-service/models/` but are **not committed**. `model.pt` is
  6,206,618 bytes with SHA-256
  `f58a0cac509b3718b80dd3b221c54788a2a58d4813e21a03a8f0c543ec17f464`.
- The three mixed BATTERY/PCB near-duplicate groups are **unresolved**. See
  `docs/review/mixed-groups.md`, `docs/review/review-record.csv` and the contact
  sheet beside them.
- The model supports only PCB, CABLE and BATTERY. MOTOR, ALUMINIUM and PLASTIC
  remain unsupported.
- Unknown rejection was added on 11 December 2026: a kNN rule in the embedding
  space rejects 84.9% of ETID unknown images (keyboard, laptop, mobile, mouse)
  at a 2.83% known rejection rate. About 15% of unknowns still pass. This is a
  partial result, not a guarantee. No field photo was tested.
- The ETID licence review for third-party content is still outstanding. The
  model is an experimental evaluation, not commercially cleared and not
  production ready.
- Human confirmation always decides the material. An AI result is a suggestion.

## Quick start (inference service, local)

```bash
cd ai/inference-service
python -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
pip install -r requirements.txt
export MODEL_PATH=./models/model.pt
export MODEL_METADATA_PATH=./models/metadata.json
uvicorn app.main:app --host 127.0.0.1 --port 8090
```

Health: `GET http://127.0.0.1:8090/health`

## Prepare, train and evaluate

```bash
cd ai/training
pip install -r requirements-train.txt
python prepare_dataset.py --input ./raw --output ./data --report ./data/report.json
python train.py --data ./data --output ./runs/v1 --epochs 20
python evaluate.py --run ./runs/v1 --data ./data --out ./runs/v1/evaluation
```

Copy `runs/v1/model.pt`, `runs/v1/metadata.json` and the exported
`reference_embeddings.npz` to `ai/inference-service/models/`.

## Unknown-material rejection

The final rule and threshold are built with:

```bash
cd ai/training
python build_unknowns.py --etid <ETID folder> --prepared <prepared> --out <unknown-eval>
python rejection_experiment.py --run <run> --data <prepared> \
    --unknowns <unknown-eval> --out <reports>
python calibrate.py --cache <reports>/rejection_features.npz \
    --out <reports>/calibration.json
python export_rejection_model.py --cache <reports>/rejection_features.npz \
    --report <reports>/rejection_evaluation.json --run <run> --service models
```

`rejection_experiment.py` tunes on dev data only and opens the final unknown set
once. Results are in `docs/EVALUATION.md`.

## Field validation

No field photo exists yet. The collection system is ready: consent template,
sample plan for about 150 photos, naming convention, labelling guide, manifest
template, review record and `training/evaluate_field.py`. See
`docs/FIELD-VALIDATION.md` and `training/field-consent-template.md`. Do not
state a field accuracy until real photos are collected.

## Rejection threshold

The production threshold stays at 0.745773. A dev-only comparison of five
operating points (1% to 10% known rejection) is in
`docs/EVALUATION.md` and `CircularChain-Datasets/reports/threshold_analysis.json`.
The 3% point (0.758813) is the first candidate for a field test. Rebuild it with:

```bash
cd ai/training
python threshold_analysis.py --cache <reports>/rejection_features.npz \
    --out <reports>/threshold_analysis.json
```

## Browser and Docker checks

The UI was walked with the real model on 11 December 2026: supported,
unsupported, uncertain, confirmation, correction, AI-unavailable and Tamil. Two
gaps are open: the pre-lot photo preview URL returns 403, and an unavailable AI
service writes no audit row. Details in `docs/MODEL-REPORT.md`.

## Connect Spring Boot

Set these environment variables for the backend:

```
AI_ENABLED=true
AI_SERVICE_URL=http://inference:8090
AI_CONNECT_TIMEOUT_MS=2000
AI_READ_TIMEOUT_MS=8000
```

The default Compose stack already connects the backend through the internal
service name `inference`. The inference port is not published.

## Important limits

- ETID (Mendeley, CC BY 4.0) covers PCB, CABLE and BATTERY. It was downloaded
  through the public API and used for the `etid-v1` model.
- TrashNet and TACO do not contain the six CircularChain e-waste categories
  (PCB, CABLE, BATTERY, MOTOR, ALUMINIUM, PLASTIC), and their per-photo rights
  are unclear. See `docs/DATASET-REPORT.md`.
- A six-class model is only honest after CircularChain collects and labels its
  own images with permission.
- Human confirmation always decides the material. An AI result is a suggestion.
- `SIMULATED` prices and AI estimates never become the agreed transaction price.

## Docker runtime check (10 December 2026, before weights existed, and 11 December 2026 with weights)

The `ai` profile was built and started for real. The container is non-root
(uid 10001), read-only, has no published port, mounts `models/` read-only and
reported `degraded` while `model.pt` was absent. The backend reached its
`/health` from the compose network. No prediction was attempted because the
model was not loaded.

The real weights were mounted and used through the Compose `ai` profile on
11 December 2026. See `docs/INFERENCE-API.md` and `docs/FINAL-REPORT.md` for the
exact checks that passed and those that did not.

## Training results (2026-12-11)

- Dataset audit passed after the split was rebuilt to keep near-duplicate groups
  together: 2,829 images, 0 missing files, 0 hash mismatches, 0 exact
  duplicates, 0 near-duplicate groups across splits.
- Split: train 1,981 / val 424 / test 424 (BATTERY 1,011/217/217, CABLE
  129/27/27, PCB 841/180/180). Dataset hash
  `e8ad5d65f235dc66ad6c94c6128835fb5b720b74ef87b753eeb2891b72df3b29`.
- Training: AdamW, class-weighted cross entropy, 20 epochs, best validation
  macro F1 0.9949 at epoch 15, seed 1337, GTX 1650, 1,487.6 s.
- Test: accuracy 0.9953, macro precision/recall/F1 0.9970/0.9963/0.9966.
  Baseline (always BATTERY): accuracy 0.5118, macro F1 0.2257. Confusion: two
  PCB images predicted as BATTERY, nothing else wrong.

Run the pipeline again with:

```bash
cd ai/training
python embed_dataset.py --data <prepared> --out <embeddings.npz>
python audit_dataset.py --data <prepared> --report <audit.json> --embeddings <embeddings.npz>
python fix_split.py --data <prepared> --embeddings <embeddings.npz> --report <resplit.json>
python train.py --data <prepared> --output <run> --dataset-report <audit.json>
python evaluate.py --run <run> --data <prepared> --out <run>/evaluation
```

## Datasets (acquired 2026-12-10)

- Primary: ETID v1 (Mendeley, DOI 10.17632/bndsgcspbx.1, CC BY 4.0 with a
  third-party-content caveat). Downloaded, verified (2,138,154,315 bytes,
  SHA-256 518d1f20407f23ae4a09b7cd9da30877799e815907fc602c43ba25c214bc9b63),
  extracted and validated: 6269 images, 7 classes, 0 corrupt.
  Only Battery, Cable and PCB map to CircularChain classes. Prepared subset:
  2829 images (PCB 1201, CABLE 183, BATTERY 1445), split 1981/424/424.
  That split was rebuilt on 11 December 2026; its hash is
  `e8ad5d65f235dc66ad6c94c6128835fb5b720b74ef87b753eeb2891b72df3b29`.
  The earlier hash `328808ba...` describes the pre-audit split.
- Secondary: Bangladeshi E-Waste (Mendeley, DOI 10.17632/77383kmdnw.1,
  CC BY 4.0). Downloaded and verified (72,987,704 bytes). 2157 images,
  12 YOLO classes. Validated only; NOT prepared or merged (Roboflow augmented
  export; requires review). Maps to BATTERY, PCB, PLASTIC only.
- MOTOR and ALUMINIUM have no usable public data; PLASTIC only via
  Bangladeshi (pending review), Zenodo RECLAIM (CC BY 4.0, needs duplicate
  review) or TrashNet (licence review). The acquisition plan is in
  `docs/DATASET-REPORT.md`.
- Licence and distribution questions are listed in `docs/LICENCE-REVIEW.md`.
  Commercial use and weight publication are **not approved**.
- All data lives outside the repository at
  `C:\Users\91882\Desktop\CircularChain-Datasets\`. Nothing was committed.
- The prepared split was rebuilt on 11 December 2026 after a near-duplicate
audit (`audit_dataset.py`, `fix_split.py`, embedding cosine >= 0.97). The old
dataset hash is historical. See `docs/DATASET-REPORT.md`.

See `ai/docs/DATASET-REPORT.md` for full counts, mappings and caveats.
