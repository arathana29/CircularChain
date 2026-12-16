# Model files

Place a trained model here:

    model.pt         # torch state_dict from ai/training/train.py
    metadata.json    # labels, supported classes, dataset hash, config

These files are NOT committed. See ai/docs/MODEL-REPORT.md for the training,
evaluation and rollback procedure.

If `model.pt` is missing, the service reports `modelLoaded: false` and every
prediction request returns HTTP 503 `MODEL_NOT_LOADED`. The application stays
usable and shows "AI unavailable".
