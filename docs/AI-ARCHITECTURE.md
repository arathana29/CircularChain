# AI architecture

## Shape

CircularChain stays a modular monolith. One small Python service does image
inference. Java keeps authentication, authorisation, business rules, the
database and the audit trail.

```
Collector app
    |  photo + lot data
    v
Spring Boot  ---- multipart ---->  Python inference service
    |                                   (CPU, internal only)
    |  validated result
    v
PostgreSQL (ai_prediction, audit_event, handover, price_record)
```

The Python service has no database access and no public port.

## Flow

1. The collector takes a photo.
2. The app uploads it. The server checks the bytes, re-encodes the image and
   stores it privately.
3. Before lot creation the app may call `POST /api/ai/classify` for a preview.
   Nothing is stored.
4. When the lot is created, `LotService` registers an after-commit hook. The
   hook calls `AiPredictionService.inferForItem` in its own transaction.
5. `HttpLotImageInference` sends the stored file to `POST /v1/predict`.
6. The response is validated: known material code, confidence in 0..1, model
   version present. Anything else is rejected as `INVALID`.
7. A usable prediction is stored with model name, model version and a
   deterministic inference id. An uncertain result is stored as
   `NEEDS_REVIEW` with no label. Failures write an audit event.
8. The collector sees the suggestion and confirms or corrects it.
9. The confirmed material is the material used for matching and transactions.

A failed model never blocks lot creation. The hook catches every error.

## Verified behaviour in this environment

On 10 December 2026 this chain was run with a real backend on PostgreSQL 17
and a real Python service:

* Lot created, inference after commit, row stored as `SERVER_MODEL` with model
  name, version, confidence and inference id.
* Collector confirmation set the prediction to `ACCEPTED`; a material
  correction wrote `HUMAN_CORRECTION` / `CORRECTED` and left the confirmed
  material unchanged.
* With the Python service stopped, the lot was still created (HTTP 201), no
  prediction was stored, and `AI_INFERENCE_FAILED` was audited.
* The Java HTTP client must use HTTP/1.1. Offering an HTTP/2 upgrade to uvicorn
  made the file part disappear and produced a 422.

## Why deterministic inference ids

The id is `SHA-256(lot_item_id | photo_path | model_version)`. A retried upload
or an impatient double tap cannot create two prediction rows for the same
image and model. A new model version produces a new id, which is correct.

## Data

`ai_prediction` is append-only history:

| source | meaning |
| --- | --- |
| CLIENT_SUGGESTION | A label sent by the phone. Never authoritative. |
| SERVER_MODEL | A validated model result. Still only a suggestion. |
| HUMAN_CORRECTION | The human's final decision, kept for evaluation. |

Status values: SUGGESTED, ACCEPTED, REJECTED, NEEDS_REVIEW, CORRECTED.

`lot_item.material_id` is the human-confirmed material. A prediction never
writes it. `lot_item.predicted_label` is only the latest suggestion.

## Failure handling

| Failure | Result | Effect |
| --- | --- | --- |
| Service down | UNAVAILABLE | Suggestion hidden, human chooses |
| Timeout | TIMEOUT | Audited, lot unaffected |
| 503 model not loaded | UNAVAILABLE | Suggestion hidden |
| Invalid JSON or code | INVALID | Not stored as a prediction |
| Low confidence | UNCERTAIN | Stored for review, no label |
| Unsupported class or unknown material | UNSUPPORTED_CATEGORY | Audited with the reason, no label, human chooses. A kNN embedding check rejects photos that do not resemble the training set |

The frontend never shows a placeholder label. It shows "AI unavailable" and
asks the collector to choose the material.

## Price intelligence

`PriceEstimateService` prefers verified completed transactions (single-material
lots, last 365 days). If fewer than three exist it uses sourced market records.
If neither exists it reports `INSUFFICIENT_DATA` and shows no range. Simulated
records are always excluded. The result is read-only and cannot become the
agreed price.

## Recycler recommendations

The existing deterministic matcher is kept. Hard filters: active, authorised,
accepts every material, published price, within the distance limit. Ranking:
net return (0.55), reliability from real transactions (0.25), quantity fit
(0.20). Every result carries a plain-language explanation. AI confidence is not
used to rank recyclers and a prediction is never the sole basis for a match.

## Privacy

- The browser never sends a prediction that is stored as a server model result.
- Logs contain an inference id and a status, not image bytes or personal data.
- The model service is internal and receives one image at a time.
- Production photos are not exported for retraining automatically. See
  `ai/docs/EVALUATION.md`.

## Deployment

The inference service is in both compose files under the optional `ai` profile.
It has no published port, a read-only model mount, a health check and resource
limits. Enable it with:

```bash
AI_ENABLED=true docker compose --profile ai up -d --build
```

To roll back a model, point `MODEL_PATH` and `MODEL_METADATA_PATH` at the
previous version directory and restart only the inference container. Stored
predictions keep their old `model_version`.
