# Field validation: collection system and status

Status: **collection not started. 0 field photos. No field accuracy exists.**
The system below is ready to use. It has not been used.

ETID photos were taken by other people, often on a kiosk with a repeated
background. They do not show how the model behaves on a CircularChain
collector's phone, in a shop, in daylight or on a dirty object. This document
defines how to measure that without inventing results.

## Rules

1. Collect only with explicit permission. Record a consent reference for every
   photo.
2. Do not train on field photos. They are an evaluation set only.
3. Do not use photos uploaded by production users unless the privacy notice and
   consent allow evaluation and a reviewer approves the export.
4. Do not change the rejection threshold after looking at field results. If the
   threshold must change, use a separate development set and document it.
5. Report the number of photos, the conditions and the acceptance rate beside
   every accuracy number.
6. Never collect identifiable people, faces, private documents, number plates
   or precise location data. The object is the subject, not the person.

## Target set: about 150 photos

| Group | Material label | Target |
| --- | --- | --- |
| Supported | PCB | 25 |
| Supported | CABLE | 25 |
| Supported | BATTERY | 25 |
| Unsupported e-waste | MOTOR | 10 |
| Unsupported e-waste | ALUMINIUM | 10 |
| Unsupported e-waste | PLASTIC | 10 |
| Unsupported e-waste | Keyboard (label `UNKNOWN`) | 8 |
| Unsupported e-waste | Laptop (label `UNKNOWN`) | 8 |
| Unsupported e-waste | Mobile (label `UNKNOWN`) | 8 |
| Unsupported e-waste | Mouse (label `UNKNOWN`) | 8 |
| Ambiguous | Mixed electronic waste (label `UNKNOWN`) | 8 |
| Negative | Unrelated object or background (label `UNKNOWN`) | 5 |

`material_label` is the material the item actually is. Use a supported code
(PCB, CABLE, BATTERY) for a supported material. Use `UNKNOWN` for anything
else, including motor, aluminium, plastic, keyboard, laptop, mobile, mouse,
mixed piles and background only. Do not write `MOTOR` as a label: the model
must never be scored as if motor were a class it knows. Put the real object
name in `notes` instead.

## Variety to cover

Spread the 150 photos over these values. Do not fill the set with one phone in
one room.

| Field in manifest | Values |
| --- | --- |
| `device` | at least two ordinary Android phones, model name recorded |
| `lighting` | indoor-bright, indoor-dim, sunlight, shade, flash |
| `environment` | shop, street, yard, vehicle, conveyor |
| `background` | table, floor, hand, crate, waste pile |
| `distance` | close-up, 30 cm, 1 m |
| `angle` | top, 45 degrees, side |
| `object_count` | single, multiple |
| `obscured` | none, partial |
| `condition` | clean, dirty, damaged, wet, blurred, multi_object |

Partly hidden material and several objects in one photo are included on
purpose: they are realistic and they are where the model is weakest.

## Consent guidance

- Ask the person who owns the item and the place before you take a photo.
- Explain in plain words: the photo tests a phone app, it is not sold, it is
  not posted publicly, and the person can ask for it to be deleted.
- Record one consent line per photo or per collection session. A session
  consent must list the image IDs it covers.
- Store consent records separately from the photos, in a locked folder. Do not
  put names in the manifest; use a consent reference such as `CONSENT-0007`.
- A photo without a consent reference is not used. `evaluate_field.py` lists
  such rows in `rowsWithoutConsent`.
- Delete a photo and its row if the person withdraws permission.

Template: `ai/training/field-consent-template.md`.

## Image naming convention

```
F<number>_<material>_<condition>_<device>.jpg
```

- `F` then a four-digit sequence, unique in the set: `F0001`.
- `material`: `pcb`, `cable`, `battery`, or `unknown`.
- `condition`: one short word from the `condition` column, for example
  `clean`, `dim`, `blurred`, `multi`.
- `device`: short code for the phone, for example `redmi9`.

Example: `F0032_pcb_dim_redmi9.jpg`.

Rules: lowercase, ASCII only, no spaces, no person's name, no address. Keep the
original file when you can; if you must resize, record it in `notes`.

## Category labelling guide

| What you see | `material_label` | Note |
| --- | --- | --- |
| Bare or populated circuit board | `PCB` | A board inside a device is still PCB if the board is the subject |
| Insulated wire, cable bundle, charger cable | `CABLE` | Include coiled and cut cable |
| Battery cell, battery pack, power bank | `BATTERY` | Note if it is swollen or leaking |
| Electric motor, fan motor, compressor | `UNKNOWN` | `notes`: motor |
| Aluminium sheet, extrusion, can, heatsink | `UNKNOWN` | `notes`: aluminium |
| Plastic casing, bucket, pipe | `UNKNOWN` | `notes`: plastic |
| Keyboard, laptop, phone, mouse | `UNKNOWN` | `notes`: the object name |
| Pile of several materials | `UNKNOWN` | `notes`: which objects are visible; do not pick one |
| Wall, floor, hand, empty table | `UNKNOWN` | `notes`: background only |
| Not sure | leave the row out | Ask a second person; do not guess |

Two people should agree on the label of any photo that is not obvious. Record
the second person's role in `notes` (not their name).

## Procedure

1. Copy `ai/training/field-manifest-template.csv` to
   `CircularChain-Datasets/field/manifest.csv`.
2. Put photos in `CircularChain-Datasets/field/images/`. Keep both outside Git.
3. Fill one row per photo. Use absolute paths in `path`.
4. Take a backup of the folder before evaluation. Keep it read-only.
5. Run the model on the manifest:

   ```bash
   cd ai/training
   python evaluate_field.py \
       --manifest "C:/Users/91882/Desktop/CircularChain-Datasets/field/manifest.csv" \
       --run "C:/Users/91882/Desktop/CircularChain-Datasets/runs/etid-v1" \
       --service "../inference-service/models" \
       --out "C:/Users/91882/Desktop/CircularChain-Datasets/field/evaluation.json"
   ```

6. Freeze the result file and its hash. Do not re-run with a different
   threshold and publish the better one.
7. Review the report with a second person. Publish the model version, weights
   checksum, reference checksum, threshold, date, photo count and per-condition
   table.

## What the report contains

- Model version, weights SHA-256, reference file SHA-256 and both thresholds.
  A result is valid only for that exact model and threshold.
- Total photos, accepted photos, coverage and rejection rate.
- Outcome counts: accepted label, uncertain, unsupported.
- Accuracy on accepted photos, with a Wilson 95% interval.
- Supported-class false rejection rate.
- Unsupported photos wrongly accepted as a supported material, and the rate.
- A per-material table and a confusion matrix for accepted supported photos.
- Per-condition rejection rate and accuracy.
- One row per photo without personal data, plus rows that had no consent
  reference.

## Acceptance criteria (proposed - must be confirmed before collection)

The following criteria are a proposal for the product owner and safety reviewer. They are
not approved and no field data exists yet. Pre-register the accepted values before opening
the field set; do not change a threshold after seeing the results.

| Criterion | Proposed minimum | Why |
| --- | --- | --- |
| Consented photos | At least 150, covering every group in the target table, each with a consent reference | The target set is designed to cover supported, unsupported and ambiguous objects |
| Field coverage | At least 80% of supported-material photos receive a label (not UNCERTAIN/UNSUPPORTED/rejected) | A model that rejects most real phone photos is not useful |
| Accuracy on accepted supported photos | At least 90%, with the Wilson 95% lower bound reported | One field result is not a guarantee; report uncertainty |
| Supported-class false rejection | At most 10% | Keep the human workload acceptable while respecting the 2% dev budget |
| Unsupported false acceptance | At most 15%, reported separately for motors, aluminium, plastic and the other unknowns | Unknown items must not be confidently labelled as PCB/CABLE/BATTERY |
| Safety-critical errors | Any battery/cable safety mislabel is reviewed by a second person before use | Safety guidance must not depend on a wrong label |
| Reproducibility | Model version, weight SHA-256, reference SHA-256, both thresholds, date, photo count and per-condition table are published with the result | A result is valid only for that locked model and threshold |
| Failure condition | If criteria fail, keep the human confirmation requirement and do not claim production accuracy | Field failure is a product decision, not a reason to tune on the field set |

Any change to these criteria, the model, the reference embeddings or the rejection threshold
after field results are seen requires a new version and a new untouched field set.

## Current status

| Item | Status |
| --- | --- |
| Consent process | Prepared, not run |
| Field manifest | Template only, no rows |
| Field photos | **0** |
| Field accuracy | **No result. Do not state a field accuracy.** |
| Field false-acceptance rate | **No result** |
| Field evaluation script | Tested on 3 non-field images in a temp folder; not on field data |

Until this table has real numbers, treat all accuracy claims as ETID test-set
results only.
