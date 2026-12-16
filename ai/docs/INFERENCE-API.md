# Inference API

Base URL inside the Compose network: `http://inference:8090`.
The service is internal. Do not publish the port.

## GET /health

```json
{
  "status": "ok",
  "modelLoaded": true,
  "modelName": "mobilenet_v3_small",
  "modelVersion": "etid-v1",
  "supportedClasses": ["BATTERY", "CABLE", "PCB"]
}
```

`status` is `degraded` when the model is missing. The HTTP status is still 200
so a health check can read the reason without treating the container as dead.

## GET /version

Returns the service name, model name, version, labels, supported classes,
unsupported classes, the rejection method and threshold, and the training
metadata. No secrets are included. For `etid-v1` the response contains `labels`
and `supportedClasses` = `["BATTERY", "CABLE", "PCB"]`, `unsupportedClasses` =
`["MOTOR", "ALUMINIUM", "PLASTIC"]`, `rejectionMethod` = `knn_cosine` and
`rejectionThreshold` = `0.745773`, taken from `metadata.json`.

## POST /v1/predict

Multipart form, field `file`. JPEG or PNG, 5 MB maximum.

### Success

```json
{
  "status": "OK",
  "materialCode": "CABLE",
  "confidence": 0.9123,
  "candidateCode": "CABLE",
  "candidateConfidence": 0.9123,
  "candidates": [
    {"materialCode": "CABLE", "confidence": 0.9123},
    {"materialCode": "PLASTIC", "confidence": 0.0412}
  ],
  "modelName": "mobilenet_v3_small",
  "modelVersion": "v1",
  "inferenceId": "6f1c...",
  "processedAt": "2026-12-10T10:00:00+00:00",
  "rejectionReason": null,
  "message": null
}
```

### Uncertain or unsupported

`materialCode` is `null` in both of these cases. A client must ask the human to
choose the material. The candidate is included for transparency only.

| status | rejectionReason | Meaning |
| --- | --- | --- |
| `UNCERTAIN` | `low_confidence` | Top softmax score is below `CONFIDENCE_THRESHOLD` |
| `UNSUPPORTED_CATEGORY` | `no_similar_training_example` | The photo is not close enough to any training image (kNN rule) |
| `UNSUPPORTED_CATEGORY` | `unsupported_category` | The best class is not in `supportedClasses` |

The kNN rule compares the model's penultimate embedding with 1,981 training
embeddings. It needs `reference_embeddings.npz` next to `metadata.json`. If that
file is missing, the model is reported as not loaded and `/v1/predict` returns
503. The service never falls back to accepting everything.

This rejection is partial. In the final ETID unknown set it rejected 84.9% of
Keyboard, Laptop, Mobile and Mouse photos at a 2.83% known rejection rate. It
has not been tested on field photos, motors, aluminium or plastic.

### Errors

| HTTP | code | Meaning |
| --- | --- | --- |
| 400 | INVALID_IMAGE | The upload could not be read |
| 413 | FILE_TOO_LARGE | More than 5 MB |
| 422 | INVALID_IMAGE | Not a real JPEG/PNG, or too many pixels |
| 503 | MODEL_NOT_LOADED | No weights, metadata or runtime |

Error body: `{"code": "...", "message": "...", "inferenceId": "..."}`.

## Configuration

| Variable | Default | Meaning |
| --- | --- | --- |
| MODEL_PATH | ./models/model.pt | Torch state_dict |
| MODEL_METADATA_PATH | ./models/metadata.json | Labels and version |
| MAX_UPLOAD_BYTES | 5242880 | Upload limit |
| MAX_IMAGE_PIXELS | 40000000 | Decompression guard |
| CONFIDENCE_THRESHOLD | 0.55 | Below this: UNCERTAIN |
| LOW_CONFIDENCE_THRESHOLD | 0.35 | Informational |
| REJECTION_THRESHOLD | metadata value (0.745773) | Overrides the kNN threshold; leave unset in normal use |

Model files: `model.pt`, `metadata.json` and `reference_embeddings.npz`. All
three are required for `modelLoaded=true`.

## Java integration

The uvicorn service accepts HTTP/1.1. The Java client is pinned to
`HttpClient.Version.HTTP_1_1`: an HTTP/2 upgrade offer made uvicorn drop the
multipart file part and answer 422.

`HttpLotImageInference` sends the stored photo with a deterministic request id
(trace header). It accepts only the six known codes, a confidence in 0..1 and a
non-blank model version. Any other response is treated as `INVALID` and is not
stored as a prediction.

Timeouts: `AI_CONNECT_TIMEOUT_MS` (default 2000) and `AI_READ_TIMEOUT_MS`
(default 8000). A timeout or connection error returns `TIMEOUT` or
`UNAVAILABLE`. Lot creation continues.

## Runtime verification in Docker (10 December 2026)

## Unknown-rejection verification (11 December 2026)

With the kNN rejection layer loaded (threshold 0.745773):

| Input | Observed result |
| --- | --- |
| PCB test JPEG | `OK PCB` 0.9999 |
| CABLE test image | `OK CABLE` 1.0 |
| BATTERY test JPEG | `OK BATTERY` 0.9992 |
| Keyboard (ETID) | `UNSUPPORTED_CATEGORY`, no label, reason `no_similar_training_example` |
| Mouse (ETID) | `UNSUPPORTED_CATEGORY`, candidate BATTERY 0.8513 |
| Mobile (ETID) | `UNSUPPORTED_CATEGORY`, candidate PCB 0.8556 |
| Random-noise PNG | `UNSUPPORTED_CATEGORY` |
| White PNG | `UNSUPPORTED_CATEGORY` |
| Blurred keyboard | `UNSUPPORTED_CATEGORY` |

The candidate class and its softmax score are still returned in
`candidateCode`/`candidateConfidence` for debugging. They are not labels and the
app does not show a percentage.

## Trained-model verification (11 December 2026, before rejection)

The service was run on Python 3.11.15 with
`ai/inference-service/models/model.pt` (version `etid-v1`) and called with real
files:

| Input | Observed result |
| --- | --- |
| PCB test JPEG | `OK PCB`, softmax 0.9999 |
| CABLE test PNG | `OK CABLE`, softmax 1.0 |
| BATTERY test JPEG | `OK BATTERY`, softmax 0.9992 |
| Plain white image | `UNCERTAIN`, top score 0.453 |
| Random-noise PNG | `OK PCB` 0.6368 |
| Blurred keyboard photo | `OK BATTERY` 0.9850 |
| Text file sent as `.png` | HTTP 422 `INVALID_IMAGE` |
| Second instance, `model.pt` missing | `/health` degraded with `weights_missing`; predict 503 `MODEL_NOT_LOADED` |

Result: the API contract works with a real checkpoint, but the model does not
reject unknown material. Noise and a keyboard were both labelled as supported
classes above 0.55. The softmax score is not calibrated and is not an
out-of-distribution check. Do not treat `status: OK` as proof that the photo
shows one of the three materials.

The Spring Boot backend was also run against this service. A real CABLE upload
produced a stored `SERVER_MODEL` prediction with `modelVersion=etid-v1`,
confidence 1.0 and an inference id. Confirmation and correction behaved as
described above. With the service stopped, lot creation still returned 201 and
no prediction was stored.

## Docker runtime verification with the real weights (11 December 2026)

Docker Desktop 29.6.1, Compose `ai` profile, real `model.pt`, `metadata.json` and
`reference_embeddings.npz` mounted read-only from
`ai/inference-service/models`.

Observed inside the running container:

| Check | Result |
| --- | --- |
| `/health` | `200 ok`, `modelLoaded=true`, `etid-v1` |
| `/version` | `rejectionMethod=knn_cosine`, `rejectionThreshold=0.745773` |
| PCB test image | `OK PCB` 0.9999 |
| Keyboard image | `UNSUPPORTED_CATEGORY`, no label, reason `no_similar_training_example` |
| User | `inference` (uid 10001) |
| Root filesystem | read-only |
| Model mount | read-only |
| CPU / memory | 1.0 CPU / 1 GiB |
| Published ports | none (`8090/tcp` exposed only) |
| Missing weights (second container, empty mount) | `/health` degraded `modelLoaded=false`; predict 503 `MODEL_NOT_LOADED` |

Through the same Compose stack, the Spring Boot backend on the internal network
created a real stored prediction from an uploaded PCB photo:
`label=PCB, confidence=0.9999, model_name=mobilenet_v3_small, model_version=etid-v1,
source=SERVER_MODEL, status=SUGGESTED`. A keyboard upload through the same path
created the lot (HTTP 201) but no prediction row, and wrote one audit event
`AI_UNSUPPORTED_CATEGORY` with `lot=...; reason=The photo does not look like any
material this model was trained on`. Human confirmation set the PCB row to
`ACCEPTED`; a correction on the unsupported item added a `HUMAN_CORRECTION`
row with status `CORRECTED` and did not change any model row. With the
inference container stopped, lot creation still returned 201 and stored no
prediction.

This is a real prediction through the Compose stack, not a host-only run.
It is one image per class, not a field evaluation.
